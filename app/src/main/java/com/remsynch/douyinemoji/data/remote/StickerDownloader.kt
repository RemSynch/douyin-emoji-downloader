package com.remsynch.douyinemoji.data.remote

import com.remsynch.douyinemoji.core.error.UnsupportedMediaException
import com.remsynch.douyinemoji.data.web.DouyinDefaults
import com.remsynch.douyinemoji.domain.model.RemoteSticker
import com.remsynch.douyinemoji.media.StickerFormat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.ByteArrayOutputStream
import java.io.IOException

data class DownloadedSticker(
    val bytes: ByteArray,
    val format: StickerFormat,
)

class StickerDownloader(
    private val client: OkHttpClient,
    private val maxBytes: Long = MAX_STICKER_BYTES,
) {
    suspend fun download(remote: RemoteSticker): DownloadedSticker = withContext(Dispatchers.IO) {
        var lastError: Throwable? = null
        repeat(MAX_ATTEMPTS) { attempt ->
            try {
                return@withContext downloadOnce(remote)
            } catch (error: UnsupportedMediaException) {
                throw error
            } catch (error: IOException) {
                lastError = error
                if (attempt < MAX_ATTEMPTS - 1) delay(RETRY_DELAY_MS)
            }
        }
        throw IOException(lastError?.message ?: "下载失败", lastError)
    }

    private fun downloadOnce(remote: RemoteSticker): DownloadedSticker {
        val request = Request.Builder()
            .url(remote.url)
            .header("User-Agent", DouyinDefaults.WEB_USER_AGENT)
            .header("Referer", "https://www.douyin.com/")
            .header("Accept", "image/avif,image/webp,image/apng,image/*,*/*;q=0.8")
            .build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw IOException("CDN 返回 HTTP ${response.code}")
            }
            val body = response.body ?: throw IOException("CDN 返回空内容")
            val declaredLength = body.contentLength()
            if (declaredLength > maxBytes) {
                throw IOException("表情文件过大")
            }
            val bytes = body.byteStream().use { input ->
                val output = ByteArrayOutputStream()
                val buffer = ByteArray(8 * 1024)
                var total = 0L
                while (true) {
                    val count = input.read(buffer)
                    if (count < 0) break
                    total += count
                    if (total > maxBytes) throw IOException("表情文件过大")
                    output.write(buffer, 0, count)
                }
                output.toByteArray()
            }
            if (bytes.isEmpty()) throw IOException("CDN 返回空内容")
            val format = StickerFormat.detect(bytes)
            if (format == StickerFormat.UNKNOWN) {
                throw UnsupportedMediaException("CDN 返回了不支持的图片格式")
            }
            return DownloadedSticker(bytes = bytes, format = format)
        }
    }

    companion object {
        private const val MAX_STICKER_BYTES = 25L * 1024 * 1024
        private const val MAX_ATTEMPTS = 2
        private const val RETRY_DELAY_MS = 350L
    }
}
