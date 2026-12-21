package com.remsynch.douyinemoji.media

import com.arthenica.mobileffmpeg.Config
import com.arthenica.mobileffmpeg.FFmpeg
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
        val inputPath = input.absolutePath
        val outputPath = output.absolutePath
        val error = when (format) {
            AnimatedOutputFormat.MP4 -> {
                val primaryError = execute(FfmpegCommandBuilder.animatedToMp4(inputPath, outputPath), output)
                if (primaryError == null) {
                    null
                } else {
                    val fallbackError = execute(
                        FfmpegCommandBuilder.animatedToMp4Fallback(inputPath, outputPath),
                        output,
                    )
                    if (fallbackError == null) null else "$primaryError；回退编码也失败：$fallbackError"
                }
            }

            AnimatedOutputFormat.GIF -> execute(
                FfmpegCommandBuilder.animatedToGif(inputPath, outputPath),
                output,
            )
        }
        if (error != null) {
            throw StickerExportException("动态表情转码失败：$error")
        }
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
