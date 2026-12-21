package com.remsynch.douyinemoji.data.local

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import com.remsynch.douyinemoji.domain.model.Sticker

@RunWith(AndroidJUnit4::class)
class ExportLogStoreTest {
    @Test fun recordsPersistAndKeepCompressionDetails() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val database = "export-history-instrumentation-test.db"
        context.deleteDatabase(database)
        val first = ExportLogStore(context, database)
        try {
            first.add(ExportLogEntry(1, "/local/a.webp", 200, "content://sample/1", "a.gif", 50, 100, true))
            first.add(ExportLogEntry(2, "/local/b.png", 80, "content://sample/2", "b.png", 80, null, false))
            first.recordSynced(listOf(Sticker("a", "https://example.com/a", "/local/a.webp", "image/webp", true, 200, 3)))
            first.close()
            val reloaded = ExportLogStore(context, database)
            try {
                val entries = reloaded.load()
                assertEquals(2, entries.size)
                assertEquals("b.png", entries[0].outputName)
                assertFalse(entries[0].compressed)
                assertTrue(entries[1].compressed)
                assertEquals(100L, entries[1].beforeCompressionBytes)
                assertEquals(50L, entries[1].outputBytes)
                assertEquals("content://sample/1", entries[1].outputUri)
                assertEquals(SyncLogEntry("/local/a.webp", 200, 3), reloaded.loadSynced().single())
            } finally { reloaded.close() }
        } finally { context.deleteDatabase(database) }
    }
}
