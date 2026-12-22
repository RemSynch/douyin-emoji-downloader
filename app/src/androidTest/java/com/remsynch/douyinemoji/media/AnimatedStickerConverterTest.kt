package com.remsynch.douyinemoji.media

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Movie
import android.media.MediaMetadataRetriever
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.remsynch.douyinemoji.domain.model.AnimatedOutputFormat
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class AnimatedStickerConverterTest {
    @Test
    fun nativeEncoderRunsAndPreservesCanvas() {
        val inst = InstrumentationRegistry.getInstrumentation()
        val context = inst.targetContext
        val nativeDir = context.applicationInfo.nativeLibraryDir
        val dir = java.nio.file.Files.createTempDirectory(context.cacheDir.toPath(), "native-gif").toFile()
        try {
            val webp = File(dir, "input.webp")
            inst.context.assets.open("noisy-test.webp").use { source -> webp.outputStream().use { source.copyTo(it) } }
            val gif = File(dir, "test.gif")
            val converter = AnimatedStickerConverter(nativeDir)
            val stages = mutableListOf<String>()
            val initial = converter.convertAnimated(webp, gif, AnimatedOutputFormat.GIF, { stages.add(it) }, 90000L)
            assertTrue(initial!! > gif.length())
            assertTrue(gif.length() < 90000)
            assertTrue(stages.toString(), stages.any { it.contains("Gifsicle 优化") } && stages.none { it.contains("不可用") })
            val timing = GifTiming.read(gif)!!
            assertEquals(96, timing.width)
            assertEquals(96, timing.height)
            assertEquals(8, timing.frames)
        } finally { dir.deleteRecursively() }
    }

    @Test
    fun benchmarkSyncedFilesWhenRequested() {
        val ranks = InstrumentationRegistry.getArguments().getString("ranks") ?: return
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val files = File(context.filesDir, "stickers").listFiles()!!.filter { it.extension == "webp" }.sortedByDescending { it.length() }
        val converter = AnimatedStickerConverter(context.applicationInfo.nativeLibraryDir)
        val gif = File.createTempFile("bench", ".gif", context.cacheDir)
        try {
            for (rank in ranks.split(",")) {
                val file = files[rank.toInt()]
                val stages = mutableListOf<String>()
                val before = converter.convertAnimated(file, gif, AnimatedOutputFormat.GIF, { stages.add(it) }, 998400L)
                val timing = GifTiming.read(gif)!!
                android.util.Log.i("GifBench", "$rank $before ${gif.length()} $timing $stages")
                assertTrue(gif.length() < 998400L)
                assertTrue(timing.frames >= 2)
                assertFalse(stages.any { it.contains("不可用") })
            }
        } finally { gif.delete() }
    }

    @Test
    fun optimizedGifKeepsAnimationAndHandlesUnreachableTarget() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val dir = File(instrumentation.targetContext.cacheDir, "gif-compression-test").apply { mkdirs() }
        try {
            val input = File(dir, "noise.webp")
            instrumentation.context.assets.open("noisy-test.webp").use { source -> input.outputStream().use { source.copyTo(it) } }
            val gif = File(dir, "noise.gif")
            val converter = AnimatedStickerConverter()
            converter.convertAnimated(input, gif, AnimatedOutputFormat.GIF)
            val original = gif.readBytes()
            assertTrue(converter.optimizeGif(gif, original.size.toLong() + 1))
            assertArrayEquals("GIF already below target should be unchanged", original, gif.readBytes())
            assertTrue("A GIF exactly at the limit should be reduced", converter.optimizeGif(gif, original.size.toLong()))
            assertTrue(gif.length() < original.size)
            val originalDuration = Movie.decodeByteArray(original, 0, original.size).duration()
            val reached = converter.optimizeGif(gif, 50 * 1024L)
            assertEquals(gif.length() < 50 * 1024L, reached)
            val optimized = Movie.decodeFile(gif.absolutePath)
            assertEquals(96, optimized.width())
            assertEquals(96, optimized.height())
            assertTrue("Duration should be preserved", kotlin.math.abs(optimized.duration() - originalDuration) <= 100)
            val lengthBefore = gif.length()
            assertFalse("One byte target is impossible", converter.optimizeGif(gif, 1L))
            val smallest = Movie.decodeFile(gif.absolutePath)
            assertTrue(GifTiming.read(gif)!!.frames in 3..7)
            assertTrue(kotlin.math.abs(smallest.duration() - originalDuration) <= 100)
            assertEquals(96, smallest.width())
            assertEquals(96, smallest.height())
            assertTrue("Best effort must not increase size", gif.length() <= lengthBefore)
        } finally { dir.deleteRecursively() }
    }

    @Test
    fun animatedWebpExportsMovingMp4AndGif() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val dir = File(instrumentation.targetContext.cacheDir, "converter-test").apply { mkdirs() }
        try {
            val input = File(dir, "input.webp")
            instrumentation.context.assets.open("animated-test.webp").use { source ->
                input.outputStream().use { source.copyTo(it) }
            }
            val converter = AnimatedStickerConverter()
            val mp4 = File(dir, "output.mp4")
            val gif = File(dir, "output.gif")
            converter.convertAnimated(input, mp4, AnimatedOutputFormat.MP4)
            converter.convertAnimated(input, gif, AnimatedOutputFormat.GIF)

            val retriever = MediaMetadataRetriever()
            try {
                retriever.setDataSource(mp4.absolutePath)
                val duration = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)!!.toLong()
                assertTrue("MP4 duration was $duration ms", duration in 800..1100)
                val first = retriever.getFrameAtTime(100_000, MediaMetadataRetriever.OPTION_CLOSEST)!!
                val last = retriever.getFrameAtTime(700_000, MediaMetadataRetriever.OPTION_CLOSEST)!!
                try { assertNotEquals("MP4 must contain changing frames", first.getPixel(16, 16), last.getPixel(16, 16)) }
                finally { first.recycle(); last.recycle() }
            } finally { retriever.release() }

            val movie = Movie.decodeFile(gif.absolutePath)
            assertNotNull("GIF must decode", movie)
            assertTrue("GIF duration was ${movie.duration()} ms", movie.duration() in 800..1100)
            val bitmap = Bitmap.createBitmap(32, 32, Bitmap.Config.ARGB_8888)
            try {
                movie.setTime(100); movie.draw(Canvas(bitmap), 0f, 0f)
                val first = bitmap.getPixel(16, 16)
                movie.setTime(700); movie.draw(Canvas(bitmap), 0f, 0f)
                assertNotEquals("GIF must contain changing frames", first, bitmap.getPixel(16, 16))
            } finally { bitmap.recycle() }
        } finally { dir.deleteRecursively() }
    }
}
