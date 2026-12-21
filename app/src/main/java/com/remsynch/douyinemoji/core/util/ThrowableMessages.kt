package com.remsynch.douyinemoji.core.util

import com.remsynch.douyinemoji.core.error.DouyinApiException
import com.remsynch.douyinemoji.core.error.LoginRequiredException
import com.remsynch.douyinemoji.core.error.WebBridgeException
import java.io.IOException

fun Throwable.toUserMessage(): String = when (this) {
    is LoginRequiredException -> "登录状态已失效，请在网页中重新登录"
    is DouyinApiException -> message
    is WebBridgeException -> message
    is IOException -> "网络连接失败，请检查网络后重试"
    else -> message?.takeIf { it.isNotBlank() } ?: "操作失败，请稍后重试"
}
