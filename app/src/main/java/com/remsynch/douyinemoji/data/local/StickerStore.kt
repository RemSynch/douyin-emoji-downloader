package com.remsynch.douyinemoji.data.local

import com.remsynch.douyinemoji.domain.model.Sticker
import com.remsynch.douyinemoji.media.StickerFormat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.MessageDigest

/**
 * Small, atomic local index plus the original sticker files.
 * No database is needed: the index is a single JSON file rewritten after a
 * complete sync, and media files are content-addressed by sticker ID.
 */
class StickerStore(
    rootDir: File,
    private val json: Json,
) {
    private val indexFile = File(rootDir, "stickers.json")
    private val mediaDir = File(rootDir, "stickers")
    private val indexMutex = Mutex()

    suspend fun load(): List<Sticker> = withContext(Dispatchers.IO) {
        indexMutex.withLock { readIndex().stickers }
    }

    suspend fun snapshot() = withContext(Dispatchers.IO) {
        indexMutex.withLock { readIndex() }
    }

    suspend fun save(stickers: List<Sticker>, checkpoint: SyncCheckpoint? = null) = withContext(Dispatchers.IO) {
        indexMutex.withLock { writeIndex(StickerIndex(stickers = stickers, checkpoint = checkpoint)) }
    }

    suspend fun clear(): Unit = withContext(Dispatchers.IO) {
        indexMutex.withLock {
            indexFile.delete()
            mediaDir.listFiles()?.forEach { it.delete() }
            mediaDir.delete()
            Unit
        }
    }

    /** Blocking; called from IO dispatchers during concurrent downloads. */
    fun writeStickerFile(id: String, format: StickerFormat, bytes: ByteArray): File {
        mediaDir.mkdirs()
        val target = File(mediaDir, "${sha256(id)}.${format.extension}")
        val temp = File(mediaDir, "${target.name}.tmp")
        temp.writeBytes(bytes)
        try {
            Files.move(
                temp.toPath(),
                target.toPath(),
                StandardCopyOption.REPLACE_EXISTING,
                StandardCopyOption.ATOMIC_MOVE,
            )
        } catch (_: Exception) {
            Files.move(
                temp.toPath(),
                target.toPath(),
                StandardCopyOption.REPLACE_EXISTING,
            )
        }
        return target
    }

    /** Removes media files that are no longer referenced by the synced index. */
    fun cleanup(referencedPaths: Set<String>) {
        mediaDir.listFiles()?.forEach { file ->
            if (file.isFile && file.absolutePath !in referencedPaths) {
                file.delete()
            }
        }
    }

    private fun readIndex(): StickerIndex {
        if (!indexFile.isFile) return StickerIndex()
        val stored = runCatching {
            json.decodeFromString<StickerIndex>(indexFile.readText(Charsets.UTF_8))
        }.getOrNull()
        if (stored == null) {
            indexFile.delete()
            return StickerIndex()
        }
        val valid = stored.stickers.filter { sticker ->
            val file = File(sticker.localPath)
            file.isFile && file.length() > 0L && file.length() == sticker.byteSize
        }
        return if (valid.size == stored.stickers.size) stored else stored.copy(
            stickers = valid,
            checkpoint = stored.checkpoint?.copy(version = null, total = null, calibratedAt = 0),
        )
    }

    private fun writeIndex(index: StickerIndex) {
        indexFile.parentFile?.mkdirs()
        val temp = File(indexFile.parentFile, "${indexFile.name}.tmp")
        temp.writeText(json.encodeToString(index), Charsets.UTF_8)
        try {
            Files.move(
                temp.toPath(),
                indexFile.toPath(),
                StandardCopyOption.REPLACE_EXISTING,
                StandardCopyOption.ATOMIC_MOVE,
            )
        } catch (_: Exception) {
            Files.move(
                temp.toPath(),
                indexFile.toPath(),
                StandardCopyOption.REPLACE_EXISTING,
            )
        }
    }

    private fun sha256(value: String): String = MessageDigest.getInstance("SHA-256")
        .digest(value.toByteArray(Charsets.UTF_8))
        .joinToString("") { "%02x".format(it) }

    @Serializable
    data class StickerIndex(
        val checkpoint: SyncCheckpoint? = null,
        val version: Int = 1,
        val stickers: List<Sticker> = emptyList(),
    )
}

@Serializable
data class SyncCheckpoint(
    val account: String?,
    val version: String?,
    val total: Int?,
    val calibratedAt: Long,
)
