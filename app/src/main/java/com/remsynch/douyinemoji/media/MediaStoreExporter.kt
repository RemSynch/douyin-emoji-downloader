package com.remsynch.douyinemoji.media

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import com.remsynch.douyinemoji.core.error.StickerExportException

/** Writes final files into DCIM/抖音表情 through scoped MediaStore APIs. */
class MediaStoreExporter(
    private val context: Context,
) {
    fun save(
        bytes: ByteArray,
        displayName: String,
        mimeType: String,
    ): Uri {
        val isVideo = mimeType.startsWith("video/")
        val collection = if (isVideo) {
            MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        } else {
            MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        }
        val resolver = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, displayName)
            put(MediaStore.MediaColumns.MIME_TYPE, mimeType)
            put(
                MediaStore.MediaColumns.RELATIVE_PATH,
                "${Environment.DIRECTORY_DCIM}/抖音表情",
            )
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }
        val uri = resolver.insert(collection, values)
            ?: throw StickerExportException("无法在相册中创建文件")
        try {
            val output = resolver.openOutputStream(uri)
                ?: throw StickerExportException("无法打开相册输出流")
            output.use { stream -> stream.write(bytes) }
            val done = ContentValues().apply {
                put(MediaStore.MediaColumns.IS_PENDING, 0)
            }
            resolver.update(uri, done, null, null)
            return uri
        } catch (error: Throwable) {
            runCatching { resolver.delete(uri, null, null) }
            if (error is StickerExportException) throw error
            throw StickerExportException(error.message ?: "写入相册失败", error)
        }
    }
}
