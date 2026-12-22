package com.remsynch.douyinemoji.data.repository

import com.remsynch.douyinemoji.data.local.StickerStore
import com.remsynch.douyinemoji.data.local.SyncCheckpoint
import com.remsynch.douyinemoji.data.remote.FavoritesPage
import com.remsynch.douyinemoji.domain.model.RemoteSticker
import com.remsynch.douyinemoji.data.local.ExportLogStore
import com.remsynch.douyinemoji.data.remote.DouyinStickerApi
import com.remsynch.douyinemoji.data.remote.StickerDownloader
import com.remsynch.douyinemoji.domain.model.DownloadFailure
import com.remsynch.douyinemoji.domain.model.Sticker
import com.remsynch.douyinemoji.domain.model.SyncOutcome
import com.remsynch.douyinemoji.domain.model.SyncStage
import com.remsynch.douyinemoji.domain.repository.StickerRepository
import com.remsynch.douyinemoji.media.AnimatedMediaInspector
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import java.io.File
import java.util.Collections
import java.util.concurrent.atomic.AtomicInteger

class StickerRepositoryImpl(
    private val api: DouyinStickerApi,
    private val downloader: StickerDownloader,
    private val store: StickerStore,
    private val syncLog: ExportLogStore,
    private val clock: () -> Long = System::currentTimeMillis,
    private val downloadConcurrency: Int = DEFAULT_CONCURRENCY,
) : StickerRepository {

    override suspend fun loadLocal(): List<Sticker> {
        val snapshot = store.snapshot()
        val owner = snapshot.checkpoint?.account
        return if (owner != null && api.accountKey != null && owner != api.accountKey) emptyList()
        else snapshot.stickers
    }

    override suspend fun clearLocal() = store.clear()

    override suspend fun sync(
        forceFull: Boolean,
        onStage: (SyncStage) -> Unit,
        onPage: (List<Sticker>) -> Unit,
    ): SyncOutcome {
        val snapshot = store.snapshot()
        val checkpoint = snapshot.checkpoint
        val account = api.accountKey
        val switched = checkpoint?.account != null && account != null && account != checkpoint.account
        val previousList = if (switched) emptyList() else snapshot.stickers
        val previous = previousList.associateBy { it.id }
        val full = forceFull || previous.isEmpty() || needsCalibration(checkpoint, account, clock())
        val accumulated = mutableListOf<Sticker>()
        val failures = mutableListOf<DownloadFailure>()
        var added = 0
        var refreshed = 0
        var pages = 0
        val first = scanFavorites(
            fetch = { cursor ->
                onStage(SyncStage.Fetching(++pages, full))
                api.fetchFavoritesPage(cursor)
            },
            unchanged = { !full && matchesCheckpoint(checkpoint, previousList, it) },
        ) { remote ->
            val cached = remote.mapNotNull { item ->
                previous[item.id]?.takeIf { reusable(it, item, full) }
                    ?.let { old ->
                        // A routine ID hit must not erase the resource identity needed by calibration.
                        if (full || old.contentHash == item.contentHash && item.contentHash != null)
                            old.copy(contentHash = item.contentHash, remoteUrl = item.url)
                        else old
                    }
            }.associateBy { it.id }
            val missing = remote.filterNot { it.id in cached }
            val (downloads, errors) = downloadPage(missing, previous, onStage)
            val failedIds = errors.mapTo(hashSetOf()) { it.id }
            val written = downloads.filterNot { it.id in failedIds }
            failures.addAll(errors)
            added += written.count { it.id !in previous }
            refreshed += written.count { it.id in previous }
            val available = cached + downloads.associateBy { it.id }
            accumulated.addAll(remote.mapNotNull { available[it.id] })
            if (written.isNotEmpty()) {
                withContext(Dispatchers.IO) { syncLog.recordSynced(written, time = clock()) }
                val loaded = accumulated.mapTo(hashSetOf()) { it.id }
                val partial = accumulated + previousList.filterNot { it.id in loaded }
                // An interrupted run must not leave a reusable version marker.
                store.save(partial, SyncCheckpoint(account, null, null, 0L))
                onPage(partial)
            }
        } ?: return SyncOutcome(previousList, emptyList(), previous.size, false, 0, 0, pages)

        val marker = if (failures.isEmpty()) SyncCheckpoint(
            account, first.version, first.total, if (full) clock() else checkpoint!!.calibratedAt,
        ) else SyncCheckpoint(account, null, null, 0L)
        store.save(accumulated, marker)
        return SyncOutcome(accumulated, failures, accumulated.size + failures.count { it.id !in previous },
            full, added, refreshed, pages)
    }

    private suspend fun downloadPage(
        remote: List<RemoteSticker>,
        previous: Map<String, Sticker>,
        onStage: (SyncStage) -> Unit,
    ): Pair<List<Sticker>, List<DownloadFailure>> {
        val results = arrayOfNulls<Sticker>(remote.size)
        val failures = Collections.synchronizedList(mutableListOf<DownloadFailure>())
        val completed = AtomicInteger(0)

        coroutineScope {
            val semaphore = Semaphore(downloadConcurrency)
            remote.forEachIndexed { index, item ->
                launch(Dispatchers.IO) {
                    semaphore.withPermit {
                        try {
                            val downloaded = downloader.download(item)
                            val file = store.writeStickerFile(
                                id = item.id,
                                format = downloaded.format,
                                bytes = downloaded.bytes,
                            )
                            results[index] = Sticker(
                                id = item.id,
                                remoteUrl = item.url,
                                contentHash = item.contentHash,
                                localPath = file.absolutePath,
                                mimeType = downloaded.format.mimeType,
                                animated = AnimatedMediaInspector.isAnimated(
                                    downloaded.bytes,
                                    downloaded.format,
                                ),
                                byteSize = downloaded.bytes.size.toLong(),
                                updatedAt = clock(),
                            )
                        } catch (cancel: CancellationException) {
                            throw cancel
                        } catch (error: Exception) {
                            // Keep a previously downloaded copy if the refresh failed.
                            val fallback = previous[item.id]?.takeIf { old ->
                                File(old.localPath).let { it.isFile && it.length() > 0L }
                            }
                            if (fallback != null) results[index] = fallback
                            failures += DownloadFailure(
                                id = item.id,
                                url = item.url,
                                reason = error.message?.takeIf { it.isNotBlank() } ?: "下载失败",
                            )
                        }
                        val done = completed.incrementAndGet()
                        onStage(SyncStage.Downloading(done = done, total = remote.size))
                    }
                }
            }
        }

        return results.filterNotNull() to failures.toList()
    }

    private companion object {
        const val DEFAULT_CONCURRENCY = 4
    }
}

internal fun needsCalibration(marker: SyncCheckpoint?, account: String?, now: Long): Boolean =
    marker == null || marker.calibratedAt <= 0L || account != marker.account || now - marker.calibratedAt !in 0 until 7 * 86_400_000L

internal fun reusable(old: Sticker, item: RemoteSticker, full: Boolean): Boolean {
    if (old.contentHash != null && item.contentHash != null) return old.contentHash == item.contentHash
    // Ignore temporary CDN query signatures, but recheck asset changes during calibration.
    fun path(url: String) = url.substringBefore('?').substringAfter("://").substringAfter('/')
    return !full || path(old.remoteUrl) == path(item.url)
}

internal fun matchesCheckpoint(marker: SyncCheckpoint?, local: List<Sticker>, page: FavoritesPage): Boolean =
    marker?.account != null && page.version != null && page.version == marker.version &&
        page.total != null && page.total == marker.total && page.hasMore == true &&
        !page.nextCursor.isNullOrBlank() && page.nextCursor != "0" && page.stickers.isNotEmpty() &&
        page.stickers.size <= local.size && page.stickers.withIndex().all { (i, item) ->
            local[i].id == item.id && reusable(local[i], item, true)
        }

/** A page of familiar IDs is never a stop signal. Only a validated snapshot may skip pagination. */
internal suspend fun scanFavorites(
    fetch: suspend (String) -> FavoritesPage,
    unchanged: (FavoritesPage) -> Boolean,
    consume: suspend (List<RemoteSticker>) -> Unit,
): FavoritesPage? {
    val visited = mutableSetOf<String>()
    val seen = mutableSetOf<String>()
    var cursor = "0"
    val first = fetch(cursor)
    var rawCount = 0
    repeat(100) { index ->
        check(visited.add(cursor)) { "分页游标重复，请重试" }
        val page = if (index == 0) first else fetch(cursor)
        check(page.hasMore != null) { "分页状态缺失，已保留本地收藏" }
        check(page.version == first.version && page.total == first.total) { "同步期间收藏发生变化，请重新同步" }
        if (index == 0 && unchanged(first)) return null
        rawCount += page.rawCount
        consume(page.stickers.filter { seen.add(it.id) })
        if (!page.hasMore) {
            check(first.total == null || rawCount == first.total) { "收藏数量不一致，已保留本地收藏，请重试" }
            return first
        }
        val next = page.nextCursor
        check(!next.isNullOrBlank() && next != "0" && next !in visited) { "下一页游标无效，已保留本地收藏" }
        cursor = next
    }
    error("分页超过上限，请重试")
}
