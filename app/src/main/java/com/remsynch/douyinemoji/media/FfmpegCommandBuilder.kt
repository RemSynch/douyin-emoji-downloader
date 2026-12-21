package com.remsynch.douyinemoji.media

import com.remsynch.douyinemoji.domain.model.AnimatedOutputFormat

/** Pure command construction, kept free of Android APIs so it can be unit tested. */
object FfmpegCommandBuilder {
    /**
     * Primary MP4 path uses OpenH264, which is present in the bundled
     * Mobile-FFmpeg build. `-vsync vfr` keeps the WebP frame timestamps.
     */
    fun animatedToMp4(inputPath: String, outputPath: String): String =
        "-y -hide_banner -loglevel error -i ${quote(inputPath)} -vsync vfr " +
            "-c:v libopenh264 -b:v 1500k -pix_fmt yuv420p " +
            "-vf \"scale=trunc(iw/2)*2:trunc(ih/2)*2\" " +
            "-movflags +faststart ${quote(outputPath)}"

    /** Fallback MP4 path uses FFmpeg's built-in MPEG-4 Part 2 encoder. */
    fun animatedToMp4Fallback(inputPath: String, outputPath: String): String =
        "-y -hide_banner -loglevel error -i ${quote(inputPath)} -vsync vfr " +
            "-c:v mpeg4 -q:v 3 -pix_fmt yuv420p " +
            "-vf \"scale=trunc(iw/2)*2:trunc(ih/2)*2\" " +
            "-movflags +faststart ${quote(outputPath)}"

    fun animatedToGif(inputPath: String, outputPath: String): String =
        "-y -hide_banner -loglevel error -i ${quote(inputPath)} -vsync vfr " +
            "-filter_complex \"[0:v]split[a][b];[a]palettegen[p];[b][p]paletteuse\" " +
            "-loop 0 ${quote(outputPath)}"

    fun commandFor(
        inputPath: String,
        outputPath: String,
        format: AnimatedOutputFormat,
    ): String = when (format) {
        AnimatedOutputFormat.MP4 -> animatedToMp4(inputPath, outputPath)
        AnimatedOutputFormat.GIF -> animatedToGif(inputPath, outputPath)
    }

    private fun quote(path: String): String = "'" + path.replace("'", "'\\''") + "'"
}
