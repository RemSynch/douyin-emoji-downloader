package com.remsynch.douyinemoji

import androidx.test.platform.app.InstrumentationRegistry
import com.remsynch.douyinemoji.data.local.ExportLogStore
import com.remsynch.douyinemoji.data.local.StickerStore
import com.remsynch.douyinemoji.data.remote.DouyinStickerApi
import com.remsynch.douyinemoji.data.remote.StickerApiParser
import com.remsynch.douyinemoji.data.remote.StickerDownloader
import com.remsynch.douyinemoji.data.repository.StickerRepositoryImpl
import com.remsynch.douyinemoji.data.web.DouyinWebSession
import kotlinx.coroutines.*
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

class SyncVerificationTest {
    @Test fun verifyAccountSnapshot(): Unit = runBlocking(Dispatchers.Main) {
        assumeTrue(InstrumentationRegistry.getArguments().getString("live") == "true")
        val ctx = InstrumentationRegistry.getInstrumentation().targetContext
        val dir = Files.createTempDirectory(ctx.cacheDir.toPath(), "sync-test").toFile()
        val session = DouyinWebSession(ctx)
        val log = ExportLogStore(ctx, File(dir, "log.db").absolutePath)
        try {
            val json = Json { ignoreUnknownKeys = true; coerceInputValues = true }
            val api = DouyinStickerApi(session, StickerApiParser(json))
            assertTrue(api.checkLogin())
            assertNotNull("Account key missing", api.accountKey)
            val store = StickerStore(dir, json)
            store.save(StickerStore(ctx.filesDir, json).load())
            var time = System.currentTimeMillis()
            val repo = StickerRepositoryImpl(api, StickerDownloader(OkHttpClient()), store, log, { time })
            suspend fun checkSync(force: Boolean, full: Boolean) {
                val result = repo.sync(force, {}, {})
                android.util.Log.i("SyncVerification", "full=${result.full} pages=${result.pages} added=${result.added} refreshed=${result.refreshed} errors=${result.failures.size} count=${result.stickers.size}")
                assertTrue(result.failures.isEmpty())
                assertEquals(full, result.full)
                if (!full) assertEquals(1, result.pages)
            }
            checkSync(false, true)
            checkSync(false, false)
            checkSync(true, true)
            time += 7 * 86400000L
            checkSync(false, true)
        } finally {
            session.destroy()
            log.close()
            dir.deleteRecursively()
        }
    }
}
