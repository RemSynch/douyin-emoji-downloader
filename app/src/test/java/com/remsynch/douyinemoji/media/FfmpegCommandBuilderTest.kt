package com.remsynch.douyinemoji.media

import com.remsynch.douyinemoji.domain.model.AnimatedOutputFormat
import org.junit.Assert.assertTrue
import org.junit.Test

class FfmpegCommandBuilderTest {
    @Test
    fun webpRetriesUseOriginalFramesAndCentisecondClock() {
        val cmd = FfmpegCommandBuilder.optimizeGif("in.ffconcat", "out.gif", 96, GifTiming(36, 3), 20, true)
        assertTrue("-f concat" in cmd && "settb=1/100,setpts=round(PTS/4),select=" in cmd)
        assertTrue("-enc_time_base 1:100" in cmd && "-final_delay 3" in cmd)
        assertTrue("max_colors=96" in cmd && "scale=" !in cmd)
    }

    @Test
    fun samplingPreservesTimestampsAndLastDelay() {
        val cmd = FfmpegCommandBuilder.optimizeGif("a.gif", "b.gif", 32, GifTiming(48, 7), 17)
        assertTrue("select=lt(mod(n*16\\,47)\\,16)" in cmd)
        assertTrue("-final_delay 7" in cmd && "setpts" !in cmd && "scale=" !in cmd)
    }

    @Test
    fun gifEncodingKeepsCanvasAndLimitsDithering() {
        for (cmd in listOf(
            FfmpegCommandBuilder.framesToGif("frames.ffconcat", "out.gif"),
            FfmpegCommandBuilder.optimizeGif("in.gif", "out.gif", 32),
        )) {
            assertTrue("scale=" !in cmd && "crop=" !in cmd)
            assertTrue("paletteuse=dither=none:diff_mode=rectangle" in cmd)
        }
    }

    @Test
    fun `builds mp4 command with even dimensions`() {
        val command = FfmpegCommandBuilder.commandFor(
            inputPath = "/data/user/0/app/cache/in.webp",
            outputPath = "/data/user/0/app/cache/out.mp4",
            format = AnimatedOutputFormat.MP4,
        )
        assertTrue(command.contains("-i '/data/user/0/app/cache/in.webp'"))
        assertTrue(command.contains("-c:v libopenh264"))
        assertTrue(command.contains("-b:v 1500k"))
        assertTrue(command.contains("-vsync vfr"))
        assertTrue(command.contains("-movflags +faststart"))
        assertTrue(command.contains("scale=trunc(iw/2)*2:trunc(ih/2)*2"))
        assertTrue(command.endsWith("'/data/user/0/app/cache/out.mp4'"))
    }

    @Test
    fun `builds mpeg4 fallback command`() {
        val command = FfmpegCommandBuilder.animatedToMp4Fallback(
            inputPath = "/tmp/in.webp",
            outputPath = "/tmp/out.mp4",
        )
        assertTrue(command.contains("-c:v mpeg4"))
        assertTrue(command.contains("-q:v 3"))
        assertTrue(command.contains("-vsync vfr"))
    }

    @Test
    fun `builds gif command with palette filter and loop`() {
        val command = FfmpegCommandBuilder.commandFor(
            inputPath = "/tmp/in.webp",
            outputPath = "/tmp/out.gif",
            format = AnimatedOutputFormat.GIF,
        )
        assertTrue(command.contains("palettegen"))
        assertTrue(command.contains("paletteuse"))
        assertTrue(command.contains("-loop 0"))
        assertTrue(command.contains("-vsync vfr"))
    }

    @Test
    fun `quotes single quotes in paths`() {
        val command = FfmpegCommandBuilder.commandFor(
            inputPath = "/tmp/it's.webp",
            outputPath = "/tmp/out.mp4",
            format = AnimatedOutputFormat.MP4,
        )
        assertTrue(command.contains("/tmp/it'\\''s.webp"))
    }
}
