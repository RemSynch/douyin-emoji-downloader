package com.remsynch.douyinemoji.domain.model

import kotlinx.serialization.Serializable

/**
 * A favorite/custom Douyin sticker that has been synchronized to local storage.
 *
 * The local file is always the original bytes returned by the CDN, so it can be
 * re-exported or inspected later without another network round trip.
 */
@Serializable
data class Sticker(
    val id: String,
    val remoteUrl: String,
    val localPath: String,
    val mimeType: String,
    val animated: Boolean,
    val byteSize: Long,
    val updatedAt: Long,
    val contentHash: String? = null,
)

enum class StickerFilter {
    All,
    Static,
    Animated,
}

enum class AnimatedOutputFormat {
    MP4,
    GIF,
}
