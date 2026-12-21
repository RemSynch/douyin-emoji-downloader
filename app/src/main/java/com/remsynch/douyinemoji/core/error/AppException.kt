package com.remsynch.douyinemoji.core.error

/** The web session is missing or expired and the user has to log in again. */
class LoginRequiredException(
    message: String = "登录状态已失效",
    cause: Throwable? = null,
) : Exception(message, cause)

/** A non-login failure reported by the Douyin web bridge. */
class DouyinApiException(
    val code: String,
    override val message: String,
    cause: Throwable? = null,
) : Exception(message, cause)

/** The WebView bridge did not answer in time or was detached. */
class WebBridgeException(
    override val message: String,
    cause: Throwable? = null,
) : Exception(message, cause)

/** The CDN returned bytes that are not a supported image format. */
class UnsupportedMediaException(
    override val message: String,
) : Exception(message)

/** Conversion or MediaStore export failed for one sticker. */
class StickerExportException(
    override val message: String,
    cause: Throwable? = null,
) : Exception(message, cause)
