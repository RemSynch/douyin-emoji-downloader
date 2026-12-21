package com.remsynch.douyinemoji.media

import com.remsynch.douyinemoji.domain.model.AnimatedOutputFormat
import org.junit.Assert.assertTrue
import org.junit.Test

class FfmpegCommandBuilderTest {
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
