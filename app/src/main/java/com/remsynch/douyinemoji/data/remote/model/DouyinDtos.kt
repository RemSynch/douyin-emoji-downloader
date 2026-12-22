package com.remsynch.douyinemoji.data.remote.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** Envelope returned by douyin_bridge.js for both login and favorites calls. */
@Serializable
data class BridgePayload(
    val ok: Boolean = false,
    val pages: List<StickerPageDto> = emptyList(),
    val error: String? = null,
    val httpStatus: Int? = null,
    val statusCode: Int? = null,
    val statusMessage: String? = null,
    val account: String? = null,
    val loggedIn: Boolean? = null,
    val hasMore: Boolean? = null,
    val nextCursor: String? = null,
)

@Serializable
data class StickerPageDto(
    @SerialName("update_version") val version: String? = null,
    @SerialName("total_counts") val total: Int? = null,
    val resources: List<StickerResourceDto> = emptyList(),
)

@Serializable
data class StickerResourceDto(
    val stickers: List<StickerDto> = emptyList(),
)

@Serializable
data class StickerDto(
    val hash: String? = null,
    @SerialName("id_str") val idStr: String? = null,
    @SerialName("animate_url") val animateUrl: StickerAssetDto? = null,
    @SerialName("static_url") val staticUrl: StickerAssetDto? = null,
)

@Serializable
data class StickerAssetDto(
    @SerialName("url_list") val urlList: List<String> = emptyList(),
)
