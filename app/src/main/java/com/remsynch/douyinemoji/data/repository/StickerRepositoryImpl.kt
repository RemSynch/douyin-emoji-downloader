package com.remsynch.douyinemoji.data.repository

import com.remsynch.douyinemoji.data.local.StickerStore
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
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import java.io.File
import java.util.Collections
import java.util.concurrent.atomic.AtomicInteger

class StickerRepositoryImpl(
    private val api: DouyinStickerApi,
    private val downloader: StickerDownloader,
    private val store: StickerStore,
    private val clock: () -> Long = System::currentTimeMillis,
    private val downloadConcurrency: Int = DEFAULT_CONCURRENCY,
) : StickerRepository {

    override suspend fun loadLocal(): List<Sticker> = store.load()

    override suspend fun clearLocal() = store.clear()

    override suspend fun sync(onStage: (SyncStage) -> Unit): SyncOutcome {
        onStage(SyncStage.Fetching)
        val remote = api.fetchFavorites()
        if (remote.isEmpty()) {
            store.save(emptyList())
            store.cleanup(emptySet())
            return SyncOutcome(stickers = emptyList(), failures = emptyList(), remoteCount = 0)
        }

        val previous = store.load().associateBy { it.id }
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

        val stickers = results.filterNotNull()
        store.save(stickers)
        store.cleanup(stickers.map { it.localPath }.toSet())
        return SyncOutcome(
            stickers = stickers,
            failures = failures.toList(),
            remoteCount = remote.size,
        )
    }

    private companion object {
        const val DEFAULT_CONCURRENCY = 4
    }
}
