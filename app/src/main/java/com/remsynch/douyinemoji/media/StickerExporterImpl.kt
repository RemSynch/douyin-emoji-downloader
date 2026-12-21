package com.remsynch.douyinemoji.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import com.remsynch.douyinemoji.core.error.StickerExportException
import com.remsynch.douyinemoji.data.preferences.AppPreferences
import com.remsynch.douyinemoji.domain.model.AnimatedOutputFormat
import com.remsynch.douyinemoji.domain.model.ExportFailure
import com.remsynch.douyinemoji.domain.model.ExportOutcome
import com.remsynch.douyinemoji.domain.model.Sticker
import com.remsynch.douyinemoji.domain.repository.StickerExporter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.security.MessageDigest

/**
 * Converts synchronized originals into gallery-friendly files:
 * - GIF, PNG, JPEG: saved byte-for-byte.
 * - static WebP: decoded to transparent PNG.
 * - animated WebP: transcoded to MP4 (default) or GIF with Mobile-FFmpeg.
 */
class StickerExporterImpl(
    private val context: Context,
    private val converter: AnimatedStickerConverter,
    private val mediaStore: MediaStoreExporter,
    private val preferences: AppPreferences,
    private val clock: () -> Long = System::currentTimeMillis,
) : StickerExporter {

    override suspend fun export(
        stickers: List<Sticker>,
        onProgress: (done: Int, total: Int) -> Unit,
    ): ExportOutcome = withContext(Dispatchers.IO) {
        val tempDir = File(context.cacheDir, "export").apply { mkdirs() }
        val failures = mutableListOf<ExportFailure>()
        var succeeded = 0
        var done = 0
        for (sticker in stickers) {
            try {
                exportOne(sticker, tempDir)
                succeeded++
            } catch (error: Throwable) {
                failures += ExportFailure(
                    id = sticker.id,
                    reason = error.message?.takeIf { it.isNotBlank() } ?: "导出失败",
                )
            }
            done++
            onProgress(done, stickers.size)
        }
        tempDir.listFiles()?.forEach { it.delete() }
        ExportOutcome(succeeded = succeeded, failures = failures)
    }

    private fun exportOne(sticker: Sticker, tempDir: File) {
        val input = File(sticker.localPath)
        if (!input.isFile || input.length() == 0L) {
            throw StickerExportException("本地表情文件不存在，请重新同步")
        }
        val bytes = input.readBytes()
        val format = StickerFormat.detect(bytes)
        when (format) {
            StickerFormat.GIF -> mediaStore.save(
                bytes = bytes,
                displayName = displayName(sticker, "gif"),
                mimeType = "image/gif",
            )

            StickerFormat.PNG -> mediaStore.save(
                bytes = bytes,
                displayName = displayName(sticker, "png"),
                mimeType = "image/png",
            )

            StickerFormat.JPEG -> mediaStore.save(
                bytes = bytes,
                displayName = displayName(sticker, "jpg"),
                mimeType = "image/jpeg",
            )

            StickerFormat.WEBP -> exportWebp(sticker, input, bytes, tempDir)

            StickerFormat.UNKNOWN -> throw StickerExportException("不支持的图片格式")
        }
    }

    private fun exportWebp(sticker: Sticker, input: File, bytes: ByteArray, tempDir: File) {
        if (AnimatedMediaInspector.isAnimatedWebp(bytes)) {
            val format = preferences.animatedFormat.value
            val extension = if (format == AnimatedOutputFormat.MP4) "mp4" else "gif"
            val tempOutput = File(tempDir, "${hashId(sticker.id)}.$extension")
            converter.convertAnimated(input, tempOutput, format)
            try {
                mediaStore.save(
                    bytes = tempOutput.readBytes(),
                    displayName = displayName(sticker, extension),
                    mimeType = if (format == AnimatedOutputFormat.MP4) "video/mp4" else "image/gif",
                )
            } finally {
                tempOutput.delete()
            }
        } else {
            mediaStore.save(
                bytes = staticWebpToPng(input),
                displayName = displayName(sticker, "png"),
                mimeType = "image/png",
            )
        }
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
}
