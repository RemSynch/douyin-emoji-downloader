package com.remsynch.douyinemoji.data.remote

import com.remsynch.douyinemoji.data.web.DouyinWebSession
import com.remsynch.douyinemoji.domain.model.RemoteSticker

class DouyinStickerApi(
    private val webSession: DouyinWebSession,
    private val parser: StickerApiParser,
) {
    suspend fun checkLogin(): Boolean {
        webSession.ensureHomeReady()
        val raw = webSession.awaitJs("window.__douyinBridge.checkLogin()")
        return parser.parseLogin(raw)
    }

    suspend fun fetchFavorites(): List<RemoteSticker> {
        webSession.ensureHomeReady()
        val raw = webSession.awaitJs(
            promiseExpression = "window.__douyinBridge.fetchFavorites()",
            timeoutMs = FAVORITES_TIMEOUT_MS,
        )
        return parser.parseFavorites(raw)
    }

    private companion object {
        // Sequential pagination of 100 items/page can legitimately take a while.
        const val FAVORITES_TIMEOUT_MS = 180_000L
    }
}
