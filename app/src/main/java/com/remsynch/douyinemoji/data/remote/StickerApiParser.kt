package com.remsynch.douyinemoji.data.remote

import com.remsynch.douyinemoji.core.error.DouyinApiException
import com.remsynch.douyinemoji.core.error.LoginRequiredException
import com.remsynch.douyinemoji.data.remote.model.BridgePayload
import com.remsynch.douyinemoji.data.remote.model.StickerAssetDto
import com.remsynch.douyinemoji.domain.model.RemoteSticker
import kotlinx.serialization.json.Json
import java.security.MessageDigest

/**
 * Parses the raw bridge JSON into domain objects.
 *
 * Selection rules match Douyin's resource structure: animated media first,
 * then static, preferring an "origin" CDN variant and keeping stable IDs.
 */
class StickerApiParser(
    private val json: Json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        explicitNulls = false
    },
) {
    fun accountKey(raw: String): String? = decode(raw).account?.takeIf { it.isNotBlank() }?.let(::sha256)

    fun parseLogin(raw: String): Boolean {
        val payload = decode(raw)
        if (!payload.ok) fail(payload)
        return payload.loggedIn ?: false
    }

    fun parseFavorites(raw: String): List<RemoteSticker> {
        val payload = decode(raw)
        if (!payload.ok) fail(payload)
        return parseStickers(payload)
    }

    fun parseFavoritesPage(raw: String): FavoritesPage {
        val payload = decode(raw)
        if (!payload.ok) fail(payload)
        val page = payload.pages.singleOrNull()
        return FavoritesPage(
            parseStickers(payload), payload.hasMore, payload.nextCursor,
            page?.version?.takeIf { it.isNotBlank() && it != "0" }, page?.total,
            payload.pages.sumOf { p -> p.resources.sumOf { it.stickers.size } },
        )
    }

    private fun parseStickers(payload: BridgePayload): List<RemoteSticker> {
        val seen = HashSet<String>()
        return payload.pages
            .flatMap { it.resources }
            .flatMap { it.stickers }
            .mapNotNull { sticker ->
                val asset = sticker.animateUrl?.takeIf { it.hasUsableUrl() }
                    ?: sticker.staticUrl?.takeIf { it.hasUsableUrl() }
                    ?: return@mapNotNull null
                val url = asset.pickUrl() ?: return@mapNotNull null
                val id = sticker.idStr?.trim()?.takeIf { it.isNotEmpty() }
                    ?: sticker.hash?.takeIf { it.isNotBlank() }?.let { "hash_$it" }
                    ?: ("url_" + sha256(url).take(32))
                if (!seen.add(id)) return@mapNotNull null
                RemoteSticker(
                    id = id,
                    contentHash = sticker.hash?.takeIf { it.isNotBlank() },
                    url = url,
                    animated = sticker.animateUrl?.hasUsableUrl() == true,
                )
            }
    }

    private fun StickerAssetDto.hasUsableUrl(): Boolean = urlList.any { it.isHttpsUrl() }

    private fun StickerAssetDto.pickUrl(): String? {
        val usable = urlList.filter { it.isHttpsUrl() }
        return usable.firstOrNull { it.contains("origin", ignoreCase = true) }
            ?: usable.firstOrNull()
    }

    private fun String.isHttpsUrl(): Boolean =
        startsWith("https://", ignoreCase = true) && length > "https://".length

    private fun decode(raw: String): BridgePayload = runCatching {
        json.decodeFromString<BridgePayload>(raw)
    }.getOrElse { error ->
        throw DouyinApiException("bad_response", "抖音接口返回格式异常", error)
    }

    private fun fail(payload: BridgePayload): Nothing {
        when (payload.error) {
            "login_required" -> throw LoginRequiredException(
                message = "登录状态已失效",
            )

            "wrong_origin" -> throw DouyinApiException(
                "wrong_origin",
                "当前页面不在抖音网页版，请返回首页后重试",
            )

            "signer_not_loaded" -> throw DouyinApiException(
                "signer_not_loaded",
                "签名脚本尚未加载完成，请刷新网页后重试",
            )

            "bridge_not_ready" -> throw DouyinApiException(
                "bridge_not_ready",
                "网页桥接尚未就绪，请稍后重试",
            )

            "http_403" -> throw DouyinApiException(
                "risk_control",
                "抖音风控校验未通过（HTTP 403），请稍后重试或更新应用",
            )

            "http_429" -> throw DouyinApiException(
                "rate_limited",
                "请求过于频繁（HTTP 429），请稍后再试",
            )

            "bad_response" -> throw DouyinApiException(
                "bad_response",
                "抖音接口返回内容异常，请稍后重试",
            )

            "api_error" -> {
                val code = payload.statusCode?.let { "（$it）" }.orEmpty()
                val detail = payload.statusMessage?.takeIf { it.isNotBlank() }
                throw DouyinApiException(
                    "api_error",
                    buildString {
                        append("抖音接口返回错误")
                        append(code)
                        if (detail != null) append("：$detail")
                    },
                )
            }

            else -> {
                val code = payload.error ?: "unknown"
                if (code.startsWith("http_")) {
                    throw DouyinApiException(
                        code,
                        "抖音接口请求失败（HTTP ${payload.httpStatus ?: code.removePrefix("http_")}）",
                    )
                }
                throw DouyinApiException(code, "抖音接口请求失败（$code）")
            }
        }
    }

    private fun sha256(value: String): String = MessageDigest.getInstance("SHA-256")
        .digest(value.toByteArray(Charsets.UTF_8))
        .joinToString("") { "%02x".format(it) }
}

data class FavoritesPage(
    val stickers: List<RemoteSticker>,
    val hasMore: Boolean?,
    val nextCursor: String?,
    val version: String? = null,
    val total: Int? = null,
    val rawCount: Int = stickers.size,
)
