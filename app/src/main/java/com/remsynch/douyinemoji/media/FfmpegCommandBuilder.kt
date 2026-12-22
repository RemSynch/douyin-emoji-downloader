package com.remsynch.douyinemoji.media

import com.remsynch.douyinemoji.domain.model.AnimatedOutputFormat

/** Pure command construction, kept free of Android APIs so it can be unit tested. */
object FfmpegCommandBuilder {
    fun optimizeGif(input: String, output: String, colors: Int, timing: GifTiming? = null,
                    keep: Int = timing?.frames ?: 0, fromFrames: Boolean = false): String {
        // Keep both endpoints and the original timestamps, including variable frame delays.
        val select = if (timing != null && keep in 2 until timing.frames) {
            val step = keep - 1
            "select=lt(mod(n*$step\\,${timing.frames - 1})\\,$step),"
        } else ""
        val delay = timing?.let { "-final_delay ${it.lastDelayCs} " } ?: ""
        val clock = if (fromFrames) "settb=1/100,setpts=round(PTS/4)," else ""
        val timeBase = if (fromFrames) "-enc_time_base 1:100 " else ""
        val source = if (fromFrames) "-f concat -safe 0" else "-ignore_loop 1"
        return "-y -hide_banner -loglevel error $source -i ${quote(input)} -vsync vfr " +
            "-filter_complex \"[0:v]${clock}${select}split[a][b];" +
            "[a]palettegen=max_colors=$colors[p];[b][p]paletteuse=dither=none:diff_mode=rectangle\" " +
            "${timeBase}-loop 0 $delay${quote(output)}"
    }

    fun framesToMp4(manifest: String, output: String, fallback: Boolean = false): String {
        val encoder = if (fallback) "-c:v mpeg4 -q:v 3" else "-c:v libopenh264 -b:v 1500k"
        return "-y -hide_banner -loglevel error -f concat -safe 0 -i ${quote(manifest)} -vsync vfr " +
            "$encoder -pix_fmt yuv420p -vf \"scale=trunc(iw/2)*2:trunc(ih/2)*2\" " +
            "-movflags +faststart ${quote(output)}"
    }

    fun framesToGif(manifest: String, output: String): String =
        "-y -hide_banner -loglevel error -f concat -safe 0 -i ${quote(manifest)} -vsync vfr " +
            "-filter_complex \"[0:v]split[a][b];[a]palettegen[p];[b][p]paletteuse=dither=none:diff_mode=rectangle\" " +
            "-loop 0 -final_delay 4 ${quote(output)}"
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
            "-filter_complex \"[0:v]split[a][b];[a]palettegen[p];[b][p]paletteuse=dither=none:diff_mode=rectangle\" " +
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
