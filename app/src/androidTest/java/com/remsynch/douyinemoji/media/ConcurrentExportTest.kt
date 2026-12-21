package com.remsynch.douyinemoji.media

import android.content.Context
import android.content.ContextWrapper
import android.content.SharedPreferences
import android.net.Uri
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.remsynch.douyinemoji.data.local.ExportLogStore
import com.remsynch.douyinemoji.data.preferences.AppPreferences
import com.remsynch.douyinemoji.domain.model.Sticker
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.Assume.assumeTrue
import com.remsynch.douyinemoji.data.local.StickerStore
import kotlinx.serialization.json.Json
import java.io.File

@RunWith(AndroidJUnit4::class)
class ConcurrentExportTest {
    @Test fun benchmarkRealCachedStickersWhenRequested() = runBlocking {
        assumeTrue(InstrumentationRegistry.getArguments().getString("benchmarkReal") == "true")
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val dbName = "export-benchmark-test.db"
        context.deleteDatabase(dbName)
        val history = ExportLogStore(context, dbName)
        val prefs = context.getSharedPreferences("export-benchmark-test", Context.MODE_PRIVATE)
        prefs.edit().clear().commit()
        val wrapped = object : ContextWrapper(context) {
            override fun getSharedPreferences(name: String?, mode: Int): SharedPreferences = prefs
        }
        try {
            val settings = AppPreferences(wrapped).apply { setGifTargetKb(900) }
            val sample = StickerStore(context.filesDir, Json { ignoreUnknownKeys = true }).load()
                .filter { it.animated && it.mimeType == "image/webp" && File(it.localPath).isFile }.take(6)
            assumeTrue(sample.size == 6)
            for (workers in listOf(1, 2, 3)) {
                val exporter = StickerExporterImpl(context, AnimatedStickerConverter(), MediaStoreExporter(context), settings, history, exportConcurrency = workers)
                val start = android.os.SystemClock.elapsedRealtime()
                val result = exporter.export(sample) { }
                val duration = android.os.SystemClock.elapsedRealtime() - start
                android.util.Log.i("ExportBenchmark", "workers=$workers count=${sample.size} ms=$duration failures=${result.failures.size} oversized=${result.oversizedCount}")
                assertEquals(sample.size, result.succeeded)
                assertTrue(result.failures.toString(), result.failures.isEmpty())
            }
        } finally {
            history.load().forEach { context.contentResolver.delete(Uri.parse(it.outputUri), null, null) }
            history.close()
            context.deleteDatabase(dbName)
            prefs.edit().clear().commit()
        }
    }

    @Test fun exportsInParallelAndRecordsEachResult() = runBlocking {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        val dbName = "concurrent-export-test.db"
        context.deleteDatabase(dbName)
        val history = ExportLogStore(context, dbName)
        val prefs = context.getSharedPreferences("concurrent-export-test", Context.MODE_PRIVATE)
        prefs.edit().clear().commit()
        val wrapped = object : ContextWrapper(context) {
            override fun getSharedPreferences(name: String?, mode: Int): SharedPreferences = prefs
        }
        val input = File(context.cacheDir, "concurrent-export-test.webp")
        try {
            instrumentation.context.assets.open("noisy-test.webp").use { source -> input.outputStream().use { source.copyTo(it) } }
            val settings = AppPreferences(wrapped).apply { setGifTargetKb(50) }
            val exporter = StickerExporterImpl(context, AnimatedStickerConverter(), MediaStoreExporter(context), settings, history, exportConcurrency = 3)
            val stickers = (1..4).map { Sticker("concurrent-test-$it", "https://example.com/$it", input.absolutePath, "image/webp", true, input.length(), 0) }
            var maxActive = 0
            val stages = mutableSetOf<String>()
            val started = android.os.SystemClock.elapsedRealtime()
            val result = exporter.export(stickers) { progress ->
                maxActive = maxOf(maxActive, progress.active.size)
                stages.addAll(progress.active.map { it.stage })
            }
            android.util.Log.i("ConcurrentExportTest", "four exports took ${android.os.SystemClock.elapsedRealtime() - started} ms; peak=$maxActive")
            assertTrue(result.failures.toString(), result.failures.isEmpty())
            assertEquals(4, result.succeeded)
            assertTrue("expected parallel work, peak=$maxActive", maxActive >= 2)
            assertTrue(stages.toString(), stages.any { it.startsWith("压缩") })
            val entries = history.load()
            assertEquals(4, entries.size)
            assertEquals(4, entries.map { it.outputUri }.toSet().size)
            assertTrue(entries.all { it.outputBytes > 0 && it.outputBytes <= 50 * 1024L })
            entries.forEach { entry ->
                val movie = context.contentResolver.openInputStream(Uri.parse(entry.outputUri)).use { android.graphics.Movie.decodeStream(it) }
                assertNotNull("GIF must be readable", movie)
                assertTrue("GIF must remain animated", movie.duration() > 0)
            }
        } finally {
            history.load().forEach { context.contentResolver.delete(Uri.parse(it.outputUri), null, null) }
            history.close()
            context.deleteDatabase(dbName)
            prefs.edit().clear().commit()
            input.delete()
        }
    }
}
