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
            val originalDuration = Movie.decodeFile(gif.absolutePath).duration()
            assertTrue("Expected to reach 50 KiB", converter.optimizeGif(gif, 50 * 1024L))
            assertTrue(gif.length() <= 50 * 1024L)
            val optimized = Movie.decodeFile(gif.absolutePath)
            assertNotNull(optimized)
            assertTrue("Duration should be preserved", kotlin.math.abs(optimized.duration() - originalDuration) <= 100)
            val lengthBefore = gif.length()
            assertFalse("One byte target is impossible", converter.optimizeGif(gif, 1L))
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
