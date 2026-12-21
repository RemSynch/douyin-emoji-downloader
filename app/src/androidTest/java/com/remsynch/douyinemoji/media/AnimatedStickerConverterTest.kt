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
