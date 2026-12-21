package com.remsynch.douyinemoji.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import com.remsynch.douyinemoji.core.error.StickerExportException
import com.remsynch.douyinemoji.data.preferences.AppPreferences
import com.remsynch.douyinemoji.data.local.ExportLogEntry
import com.remsynch.douyinemoji.data.local.ExportLogStore
import com.remsynch.douyinemoji.domain.model.AnimatedOutputFormat
import com.remsynch.douyinemoji.domain.model.ExportFailure
import com.remsynch.douyinemoji.domain.model.ExportOutcome
import com.remsynch.douyinemoji.domain.model.ExportProgress
import com.remsynch.douyinemoji.domain.model.ExportItemProgress
import com.remsynch.douyinemoji.domain.model.Sticker
import com.remsynch.douyinemoji.domain.repository.StickerExporter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import java.util.concurrent.atomic.AtomicInteger
import java.io.ByteArrayOutputStream
import java.io.File
import java.security.MessageDigest

/**
 * Converts synchronized originals into gallery-friendly files:
 * - PNG, JPEG: saved byte-for-byte; GIF: optionally compressed.
 * - static WebP: decoded to transparent PNG.
 * - animated WebP: transcoded to GIF (default) or MP4 with Mobile-FFmpeg.
 */
class StickerExporterImpl(
    private val context: Context,
    private val converter: AnimatedStickerConverter,
    private val mediaStore: MediaStoreExporter,
    private val preferences: AppPreferences,
    private val exportLog: ExportLogStore,
    private val clock: () -> Long = System::currentTimeMillis,
    private val exportConcurrency: Int = defaultExportConcurrency(context),
) : StickerExporter {
    private val logWriteFailures = AtomicInteger(0)

    override suspend fun export(
        stickers: List<Sticker>,
        onProgress: (ExportProgress) -> Unit,
    ): ExportOutcome = withContext(Dispatchers.IO) {
        val tempDir = java.nio.file.Files.createTempDirectory(context.cacheDir.toPath(), "export-batch-").toFile()
        logWriteFailures.set(0)
        val failures = mutableListOf<ExportFailure>()
        var succeeded = 0
        var oversized = 0
        var largestOversized = 0L
        var done = 0
        val lock = Any()
        val active = mutableMapOf<String, ExportItemProgress>()
        val start = android.os.SystemClock.elapsedRealtime()
        fun report() = onProgress(ExportProgress(done, stickers.size, succeeded, failures.size, start, active.values.sortedBy { it.index }))
        try {
            synchronized(lock) { report() }
            coroutineScope {
                val semaphore = Semaphore(exportConcurrency.coerceIn(1, 3))
                stickers.mapIndexed { index, sticker ->
                    async(Dispatchers.IO) {
                        semaphore.withPermit {
                            val itemDir = java.nio.file.Files.createTempDirectory(tempDir.toPath(), "item-").toFile()
                            synchronized(lock) {
                                active[sticker.id] = ExportItemProgress(index + 1, sticker.id, sticker.byteSize, "读取原图", android.os.SystemClock.elapsedRealtime())
                                report()
                            }
                            try {
                                val exceeded = exportOne(sticker, itemDir) { stage ->
                                    synchronized(lock) {
                                        active[sticker.id]?.let { active[sticker.id] = it.copy(stage = stage) }
                                        report()
                                    }
                                }
                                synchronized(lock) {
                                    if (exceeded != null) { oversized++; largestOversized = maxOf(largestOversized, exceeded) }
                                    succeeded++
                                }
                            } catch (cancel: CancellationException) {
                                throw cancel
                            } catch (error: Exception) {
                                synchronized(lock) { failures += ExportFailure(sticker.id, error.message?.takeIf { it.isNotBlank() } ?: "导出失败") }
                            } finally {
                                itemDir.deleteRecursively()
                                synchronized(lock) { active.remove(sticker.id); done++; report() }
                            }
                        }
                    }
                }.awaitAll()
            }
        } finally {
            tempDir.deleteRecursively()
        }
        ExportOutcome(succeeded = succeeded, failures = failures, oversizedCount = oversized, largestOversizedBytes = largestOversized, logFailures = logWriteFailures.get())
    }

    private fun exportOne(sticker: Sticker, tempDir: File, onStage: (String) -> Unit): Long? {
        val input = File(sticker.localPath)
        if (!input.isFile || input.length() == 0L) {
            throw StickerExportException("本地表情文件不存在，请重新同步")
        }
        val bytes = input.readBytes()
        val format = StickerFormat.detect(bytes)
        when (format) {
            StickerFormat.GIF -> {
                if (!preferences.gifCompression.value || bytes.size.toLong() < targetBytes()) {
                    onStage("原 GIF 未超目标，直接保存")
                    saveTracked(sticker, bytes, "gif", "image/gif")
                    return null
                }
                val tempOutput = File(tempDir, "${hashId(sticker.id)}.gif")
                try {
                    tempOutput.writeBytes(bytes)
                    val metTarget = converter.optimizeGif(tempOutput, targetBytes(), onStage)
                    onStage("保存到相册")
                    saveTracked(sticker, tempOutput.readBytes(), "gif", "image/gif", bytes.size.toLong())
                    return if (metTarget) null else tempOutput.length()
                } finally { tempOutput.delete() }
            }

            StickerFormat.PNG -> { onStage("保存到相册"); saveTracked(sticker, bytes, "png", "image/png") }

            StickerFormat.JPEG -> { onStage("保存到相册"); saveTracked(sticker, bytes, "jpg", "image/jpeg") }

            StickerFormat.WEBP -> return exportWebp(sticker, input, bytes, tempDir, onStage)

            StickerFormat.UNKNOWN -> throw StickerExportException("不支持的图片格式")
        }
        return null
    }

    private fun targetBytes(): Long = preferences.gifTargetKb.value.toLong() * 1024L

    private fun exportWebp(sticker: Sticker, input: File, bytes: ByteArray, tempDir: File, onStage: (String) -> Unit): Long? {
        if (AnimatedMediaInspector.isAnimatedWebp(bytes)) {
            val format = preferences.animatedFormat.value
            val extension = if (format == AnimatedOutputFormat.MP4) "mp4" else "gif"
            val tempOutput = File(tempDir, "${hashId(sticker.id)}.$extension")
            converter.convertAnimated(input, tempOutput, format, onStage)
            try {
                val beforeCompression = tempOutput.length()
                val exceeded = format == AnimatedOutputFormat.GIF && preferences.gifCompression.value &&
                    !converter.optimizeGif(tempOutput, targetBytes(), onStage)
                onStage("保存到相册")
                saveTracked(sticker, tempOutput.readBytes(), extension,
                    if (format == AnimatedOutputFormat.MP4) "video/mp4" else "image/gif",
                    if (format == AnimatedOutputFormat.GIF && preferences.gifCompression.value && beforeCompression >= targetBytes()) beforeCompression else null)
                return if (exceeded) tempOutput.length() else null
            } finally {
                tempOutput.delete()
            }
        } else {
            onStage("转换静态图片")
            saveTracked(sticker, staticWebpToPng(input), "png", "image/png")
            return null
        }
    }

    private fun saveTracked(sticker: Sticker, bytes: ByteArray, extension: String, mimeType: String, beforeCompression: Long? = null) {
        val name = displayName(sticker, extension)
        val uri = mediaStore.save(bytes, name, mimeType)
        try {
            exportLog.add(ExportLogEntry(clock(), sticker.localPath, sticker.byteSize, uri.toString(), name,
                bytes.size.toLong(), beforeCompression, beforeCompression != null && bytes.size < beforeCompression))
        } catch (_: Exception) { logWriteFailures.incrementAndGet() }
    }

    private fun staticWebpToPng(input: File): ByteArray {
        val options = BitmapFactory.Options().apply {
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val bitmap = BitmapFactory.decodeFile(input.absolutePath, options)
            ?: throw StickerExportException("静态 WebP 解码失败")
        return try {
            ByteArrayOutputStream().use { output ->
                if (!bitmap.compress(Bitmap.CompressFormat.PNG, 100, output)) {
                    throw StickerExportException("PNG 编码失败")
                }
                output.toByteArray()
            }
        } finally {
            bitmap.recycle()
        }
    }

    private fun displayName(sticker: Sticker, extension: String): String =
        "dy_${hashId(sticker.id).take(8)}_${clock()}.$extension"

    private fun hashId(id: String): String = MessageDigest.getInstance("SHA-256")
        .digest(id.toByteArray(Charsets.UTF_8))
        .joinToString("") { "%02x".format(it) }

    private companion object {
        fun defaultExportConcurrency(context: Context): Int {
            val memory = context.getSystemService(Context.ACTIVITY_SERVICE) as android.app.ActivityManager
            return when {
                memory.isLowRamDevice || memory.memoryClass <= 128 -> 1
                Runtime.getRuntime().availableProcessors() >= 4 && memory.memoryClass >= 256 -> 3
                else -> 2
            }
        }
    }
}
