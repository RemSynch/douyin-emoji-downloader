package com.remsynch.douyinemoji.data.web

import android.webkit.JavascriptInterface

/** Object exposed to the injected JS bridge. Kept public for WebView reflection. */
class DouyinJsBridge(
    private val onResolve: (requestId: String, payload: String) -> Unit,
) {
    @JavascriptInterface
    fun resolve(requestId: String, payload: String) {
        onResolve(requestId, payload)
    }
}
