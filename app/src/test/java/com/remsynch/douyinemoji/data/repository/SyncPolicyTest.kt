package com.remsynch.douyinemoji.data.repository

import com.remsynch.douyinemoji.data.local.StickerStore
import com.remsynch.douyinemoji.data.local.SyncCheckpoint
import com.remsynch.douyinemoji.data.remote.FavoritesPage
import com.remsynch.douyinemoji.domain.model.RemoteSticker
import com.remsynch.douyinemoji.domain.model.Sticker
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import org.junit.Assert.*
import org.junit.Test
import java.nio.file.Files

class SyncPolicyTest {
    private val old = Sticker("old", "https://a/image?token=1", "cache", "image/webp", true, 4, 0)
    private val item = RemoteSticker("old", "https://b/image?token=2", true)
    private val marker = SyncCheckpoint("account", "v1", 3, 100)
    private val first = FavoritesPage(listOf(item), true, "next", "v1", 3)

    @Test fun onlySkipKnownSnapshot() {
        assertTrue(matchesCheckpoint(marker, listOf(old), first))
        for (changed in listOf(first.copy(version = "v2"), first.copy(total = 4),
            first.copy(version = null), first.copy(stickers = listOf(item.copy(id = "other"))))) {
            assertFalse(matchesCheckpoint(marker, listOf(old), changed))
        }
        assertFalse(matchesCheckpoint(marker.copy(account = null), listOf(old), first))
        assertTrue(reusable(old, item, true))
        assertFalse(reusable(old, item.copy(url = "https://b/changed"), true))
        assertFalse(reusable(old.copy(contentHash = "a"), item.copy(contentHash = "b"), false))
    }

    @Test fun calibrationUsesSevenDaysAndAccount() {
        assertTrue(needsCalibration(null, "account", 100))
        assertTrue(needsCalibration(marker, "other", 100))
        assertFalse(needsCalibration(marker, "account", 100 + 604799999))
        assertTrue(needsCalibration(marker, "account", 100 + 604800000))
        assertTrue(needsCalibration(marker, "account", 99))
    }

    @Test fun newItemAfterKnownPageAndDuplicateIsFound(): Unit = runBlocking {
        val pages = listOf(first.copy(version = "v2"), FavoritesPage(
            listOf(item, item.copy(id = "new")), false, null, "v2", 3))
        val ids = mutableListOf<String>()
        scanFavorites({ pages[if (it == "0") 0 else 1] }, { matchesCheckpoint(marker, listOf(old), it) }) {
            ids.addAll(it.map { sticker -> sticker.id })
        }
        assertEquals(listOf("old", "new"), ids)
    }

    @Test fun incompleteOrChangingSnapshotCannotFinish(): Unit = runBlocking {
        for (tail in listOf(first, first.copy(version = "v2"), first.copy(hasMore = false),
            first.copy(hasMore = null), first.copy(total = 4))) {
            val result = runCatching { scanFavorites({ if (it == "0") first else tail }, { false }) {} }
            assertTrue(result.isFailure)
        }
    }

    @Test fun missingOrTruncatedFileInvalidatesCheckpoint(): Unit = runBlocking {
        val dir = Files.createTempDirectory("stickers").toFile()
        try {
            val store = StickerStore(dir, Json)
            val file = dir.resolve("image").apply { writeText("test") }
            store.save(listOf(old.copy(localPath = file.absolutePath)), marker)
            assertEquals(marker, store.snapshot().checkpoint)
            file.writeText("x")
            assertNull(store.snapshot().checkpoint?.version)
            file.delete()
            assertTrue(store.load().isEmpty())
        } finally { dir.deleteRecursively() }
    }
}
