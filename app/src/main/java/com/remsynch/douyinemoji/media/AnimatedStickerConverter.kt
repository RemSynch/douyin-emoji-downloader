package com.remsynch.douyinemoji.media

import com.arthenica.mobileffmpeg.Config
import com.arthenica.mobileffmpeg.FFmpeg
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.PorterDuff
import android.graphics.Rect
import com.facebook.animated.webp.WebPImage
import com.facebook.soloader.nativeloader.NativeLoader
import com.facebook.soloader.nativeloader.SystemDelegate
import com.remsynch.douyinemoji.core.error.StickerExportException
import com.remsynch.douyinemoji.domain.model.AnimatedOutputFormat
import java.io.File

/**
 * Thin wrapper around Mobile-FFmpeg. All calls are blocking and must run on an
 * IO dispatcher; the exporter does exactly that.
 */
class AnimatedStickerConverter {
    fun convertAnimated(
        input: File,
        output: File,
        format: AnimatedOutputFormat,
    ) {
        if (!input.isFile) {
            throw StickerExportException("本地表情文件不存在")
        }
        output.parentFile?.mkdirs()
        val parent = output.absoluteFile.parentFile ?: throw StickerExportException("输出目录无效")
        val frameDir = java.nio.file.Files.createTempDirectory(parent.toPath(), "webp-frames-").toFile()
        try {
        decodeFrames(input, frameDir)
        val inputPath = File(frameDir, "frames.ffconcat").absolutePath
        val outputPath = output.absolutePath
        val error = when (format) {
            AnimatedOutputFormat.MP4 -> {
                val primaryError = execute(FfmpegCommandBuilder.framesToMp4(inputPath, outputPath), output)
                if (primaryError == null) {
                    null
                } else {
                    val fallbackError = execute(
                        FfmpegCommandBuilder.framesToMp4(inputPath, outputPath, fallback = true),
                        output,
                    )
                    if (fallbackError == null) null else "$primaryError；回退编码也失败：$fallbackError"
                }
            }

            AnimatedOutputFormat.GIF -> execute(
                FfmpegCommandBuilder.framesToGif(inputPath, outputPath),
                output,
            )
        }
        if (error != null) {
            throw StickerExportException("动态表情转码失败：$error")
        }
        } finally {
            frameDir.deleteRecursively()
        }
    }

    /** Decode and composite WebP frames, including partial frames and disposal. */
    private fun decodeFrames(input: File, dir: File) {
        NativeLoader.initIfUninitialized(SystemDelegate())
        val image = WebPImage.createFromByteArray(input.readBytes(), null)
        try {
            val width = image.width
            val height = image.height
            if (width !in 1..2048 || height !in 1..2048 || image.frameCount !in 1..1000) {
                throw StickerExportException("动态表情尺寸或帧数过大")
            }
            val composed = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
            try {
                val canvas = Canvas(composed)
                val list = StringBuilder("ffconcat version 1.0\n")
                var lastName = ""
                for (index in 0 until image.frameCount) {
                    val frame = image.getFrame(index)
                    try {
                        val x = frame.xOffset
                        val y = frame.yOffset
                        val w = frame.width
                        val h = frame.height
                        if (w <= 0 || h <= 0 || x < 0 || y < 0 || x + w > width || y + h > height) {
                            throw StickerExportException("动态表情帧尺寸无效")
                        }
                        val rect = Rect(x, y, x + w, y + h)
                        if (!frame.isBlendWithPreviousFrame) {
                            canvas.save()
                            canvas.clipRect(rect)
                            canvas.drawColor(Color.TRANSPARENT, PorterDuff.Mode.CLEAR)
                            canvas.restore()
                        }
                        val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                        try {
                            frame.renderFrame(w, h, bitmap)
                            canvas.drawBitmap(bitmap, x.toFloat(), y.toFloat(), null)
                        } finally { bitmap.recycle() }
                        lastName = "frame%04d.png".format(java.util.Locale.US, index)
                        File(dir, lastName).outputStream().use {
                            if (!composed.compress(Bitmap.CompressFormat.PNG, 100, it)) {
                                throw StickerExportException("动态表情帧编码失败")
                            }
                        }
                        // Extremely short WebP frames are conventionally displayed for 100 ms.
                        val duration = frame.durationMs.let { if (it < 20) 100 else it }
                        list.append("file '").append(lastName).append("'\n")
                        list.append("duration ").append(String.format(java.util.Locale.US, "%.3f", duration / 1000.0)).append('\n')
                        if (frame.shouldDisposeToBackgroundColor()) {
                            canvas.save()
                            canvas.clipRect(rect)
                            canvas.drawColor(Color.TRANSPARENT, PorterDuff.Mode.CLEAR)
                            canvas.restore()
                        }
                    } finally { frame.dispose() }
                }
                // The concat demuxer needs a final packet to retain the last frame's duration.
                list.append("file '").append(lastName).append("'\n")
                File(dir, "frames.ffconcat").writeText(list.toString())
            } finally { composed.recycle() }
        } finally { image.dispose() }
    }

    /** Returns null on success, otherwise a short diagnostic string. */
    private fun execute(command: String, output: File): String? {
        output.delete()
        val returnCode = try {
            FFmpeg.execute(command)
        } catch (error: Throwable) {
            return error.message?.takeIf { it.isNotBlank() } ?: "无法启动 FFmpeg 转码"
        }
        if (returnCode != Config.RETURN_CODE_SUCCESS || !output.isFile || output.length() <= 0L) {
            output.delete()
            return Config.getLastCommandOutput()
                ?.trim()
                ?.takeLast(300)
                ?.takeIf { it.isNotBlank() }
                ?: "FFmpeg 返回码 $returnCode"
        }
        return null
    }
}
