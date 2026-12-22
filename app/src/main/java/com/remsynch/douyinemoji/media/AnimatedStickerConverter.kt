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
class AnimatedStickerConverter(nativeDir: String? = null) {
    private val gifsicle = nativeDir?.let { Gifsicle(it) }

    fun optimizeGif(file: File, targetBytes: Long, onStage: (String) -> Unit = {}): Boolean =
        compress(file, targetBytes, null, onStage)

    /** Each attempt starts at the decoded WebP frames or the untouched input GIF. */
    private fun compress(file: File, target: Long, manifest: String?, onStage: (String) -> Unit): Boolean {
        val initial = file.length()
        if (initial < target) return true
        val timing = GifTiming.read(file) ?: return false
        val dir = java.nio.file.Files.createTempDirectory(file.absoluteFile.parentFile!!.toPath(), "gif-").toFile()
        val candidate = File(dir, "encoded.gif")
        val optimized = File(dir, "optimized.gif")
        val best = File(dir, "best.gif")
        var bestSize = initial
        var bestFrames = timing.frames
        var nativeAvailable = gifsicle != null
        fun consider(result: File, expected: Int, allowMerge: Boolean = false) {
            if (result.length() !in 1 until bestSize) return
            val info = GifTiming.read(result) ?: return
            if (info.width != timing.width || info.height != timing.height ||
                info.durationCs != timing.durationCs || info.frames > expected ||
                (!allowMerge && info.frames != expected) || (timing.frames > 1 && info.frames < 2)) return
            result.copyTo(best, overwrite = true)
            bestSize = result.length()
            bestFrames = expected
        }
        fun attempt(colors: Int, keep: Int) {
            val source = if (colors == 256) file else {
                onStage("原尺寸压缩 · $colors 色 · 保留 $keep/${timing.frames} 帧")
                val command = FfmpegCommandBuilder.optimizeGif(
                    manifest ?: file.absolutePath, candidate.absolutePath, colors, timing, keep, manifest != null,
                )
                if (execute(command, candidate) != null) return
                consider(candidate, keep)
                candidate
            }
            if (bestSize < target || !nativeAvailable || (source.length() > target * 1.4 && colors > 32)) return
            onStage("Gifsicle 优化 · $colors 色")
            nativeAvailable = gifsicle?.compress(source, optimized) == true
            if (nativeAvailable) consider(optimized, keep, allowMerge = true)
            else onStage("Gifsicle 不可用，继续原尺寸编码")
        }
        try {
            val frames = timing.frames
            // Skip expensive high-colour attempts when the initial GIF is far over budget.
            for ((colors, ratio) in listOf(256 to 1.4, 128 to 1.6, 96 to 2.0, 64 to 3.0, 48 to 3.5, 32 to Double.MAX_VALUE)) {
                if (initial <= target * ratio) attempt(colors, frames)
                if (bestSize < target) break
            }
            for (colors in listOf(32, 24, 16, 8)) {
                if (bestSize < target || frames < 2) break
                val keep = if (bestFrames <= 3) bestFrames else
                    (bestFrames * 0.93 * target / bestSize).toInt().coerceIn(3, bestFrames - 1)
                if (keep == frames && colors == 32) continue
                attempt(colors, keep)
            }
            if (best.isFile) best.copyTo(file, overwrite = true)
            return file.length() < target
        } finally {
            dir.deleteRecursively()
        }
    }

    fun convertAnimated(
        input: File,
        output: File,
        format: AnimatedOutputFormat,
        onStage: (String) -> Unit = {},
        targetBytes: Long? = null,
    ): Long? {
        if (!input.isFile) {
            throw StickerExportException("本地表情文件不存在")
        }
        output.parentFile?.mkdirs()
        val parent = output.absoluteFile.parentFile ?: throw StickerExportException("输出目录无效")
        val frameDir = java.nio.file.Files.createTempDirectory(parent.toPath(), "webp-frames-").toFile()
        try {
            onStage("解码动画帧")
            val timing = decodeFrames(input, frameDir, format == AnimatedOutputFormat.GIF)
            val inputPath = File(frameDir, "frames.ffconcat").absolutePath
            val outputPath = output.absolutePath
            onStage(if (format == AnimatedOutputFormat.GIF) "生成 GIF" else "生成 MP4")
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
                    FfmpegCommandBuilder.optimizeGif(inputPath, outputPath, 256, timing, fromFrames = true),
                    output,
                )
            }
            if (error != null) {
                throw StickerExportException("动态表情转码失败：$error")
            }
            if (format != AnimatedOutputFormat.GIF) return null
            val initial = output.length()
            if (targetBytes != null) compress(output, targetBytes, inputPath, onStage)
            return initial
        } finally {
            frameDir.deleteRecursively()
        }
    }

    /** Decode and composite WebP frames, including partial frames and disposal. */
    private fun decodeFrames(input: File, dir: File, gif: Boolean): GifTiming {
        synchronized(NativeLoader::class.java) {
            if (!NativeLoader.isInitialized()) NativeLoader.init(SystemDelegate())
        }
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
                var lastDelay = 0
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
                        // The bundled concat reader has a 25 Hz time base. Expand GIF times
                        // fourfold and rescale in the filter to preserve centisecond precision.
                        lastDelay = (duration + 5) / 10
                        list.append("duration ").append(String.format(java.util.Locale.US, "%.3f", duration / (if (gif) 250.0 else 1000.0))).append('\n')
                        if (frame.shouldDisposeToBackgroundColor()) {
                            canvas.save()
                            canvas.clipRect(rect)
                            canvas.drawColor(Color.TRANSPARENT, PorterDuff.Mode.CLEAR)
                            canvas.restore()
                        }
                    } finally { frame.dispose() }
                }
                // GIF uses an explicit final delay. MP4 needs a trailing packet.
                if (!gif) list.append("file '").append(lastName).append("'\n")
                File(dir, "frames.ffconcat").writeText(list.toString())
                return GifTiming(image.frameCount, lastDelay)
            } finally { composed.recycle() }
        } finally { image.dispose() }
    }

    /** Returns null on success, otherwise a short diagnostic string. */
    private fun execute(command: String, output: File): String? {
        output.delete()
        val returnCode = try {
            // The synchronous API uses one shared execution ID; the async API gives
            // every concurrent command its own ID and callback result.
            val finished = java.util.concurrent.CountDownLatch(1)
            val result = java.util.concurrent.atomic.AtomicInteger(-1)
            val executionId = FFmpeg.executeAsync(command) { _, code -> result.set(code); finished.countDown() }
            try { finished.await() } catch (interrupted: InterruptedException) {
                FFmpeg.cancel(executionId)
                Thread.currentThread().interrupt()
                throw interrupted
            }
            result.get()
        } catch (error: Throwable) {
            return error.message?.takeIf { it.isNotBlank() } ?: "无法启动 FFmpeg 转码"
        }
        if (returnCode != Config.RETURN_CODE_SUCCESS || !output.isFile || output.length() <= 0L) {
            output.delete()
            // Mobile-FFmpeg's global last-output buffer mixes concurrent jobs.
            return "FFmpeg 返回码 $returnCode"
        }
        return null
    }
}
