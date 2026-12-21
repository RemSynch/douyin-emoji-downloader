package com.remsynch.douyinemoji.data.repository

import com.remsynch.douyinemoji.data.local.StickerStore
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

    override suspend fun loadLocal(): List<Sticker> = store.load()

    override suspend fun clearLocal() = store.clear()

    override suspend fun sync(onStage: (SyncStage) -> Unit, onPage: (List<Sticker>) -> Unit): SyncOutcome {
        val previousList = store.load()
        val previous = previousList.associateBy { it.id }
        val accumulated = mutableListOf<Sticker>()
        val seenIds = mutableSetOf<String>()
        val visitedCursors = mutableSetOf<String>()
        val failures = mutableListOf<DownloadFailure>()
        var remoteCount = 0
        var cursor = "0"
        repeat(100) {
            if (!visitedCursors.add(cursor)) error("分页游标重复，已保留已同步的表情，请重试")
            onStage(SyncStage.Fetching)
            val page = api.fetchFavoritesPage(cursor)
            val remote = page.stickers.filter { seenIds.add(it.id) }
            remoteCount += remote.size
            val downloaded = downloadPage(remote, previous, onStage)
            accumulated.addAll(downloaded.first)
            withContext(Dispatchers.IO) { syncLog.recordSynced(downloaded.first, time = clock()) }
            failures.addAll(downloaded.second)
            // Keep the previous cache until every page has been fetched successfully.
            val loadedIds = accumulated.mapTo(HashSet()) { it.id }
            val partial = accumulated + previousList.filter { it.id !in loadedIds }
            store.save(partial)
            onPage(partial)
            if (page.hasMore == null) error("接口未返回分页状态，已保留已同步的表情，无法确认是否全部加载")
            if (!page.hasMore) {
                store.save(accumulated)
                return SyncOutcome(accumulated.toList(), failures.toList(), remoteCount)
            }
            val next = page.nextCursor
            if (next.isNullOrBlank() || next == "0" || next in visitedCursors) {
                error("接口返回了无效的下一页游标，已保留已同步的表情，请重试")
            }
            cursor = next
        }
        error("分页超过上限，已保留已同步的表情，请重试")
    }

    private suspend fun downloadPage(
        remote: List<com.remsynch.douyinemoji.domain.model.RemoteSticker>,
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
                        val existing = previous[item.id]?.takeIf { old ->
                            old.remoteUrl == item.url && File(old.localPath).let { it.isFile && it.length() > 0L }
                        }
                        if (existing != null) {
                            results[index] = existing
                        } else {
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
