package com.remsynch.douyinemoji.data.remote

import com.remsynch.douyinemoji.data.web.DouyinWebSession
import org.json.JSONObject

class DouyinStickerApi(
    private val webSession: DouyinWebSession,
    private val parser: StickerApiParser,
) {
    var accountKey: String? = null
        private set

    suspend fun checkLogin(): Boolean {
        webSession.ensureHomeReady()
        val raw = webSession.awaitJs("window.__douyinBridge.checkLogin()")
        accountKey = parser.accountKey(raw)
        return parser.parseLogin(raw)
    }

    suspend fun fetchFavoritesPage(cursor: String): FavoritesPage {
        webSession.ensureHomeReady()
        val raw = webSession.awaitJs(
            promiseExpression = "window.__douyinBridge.fetchFavorites(${JSONObject.quote(cursor)})",
            timeoutMs = FAVORITES_TIMEOUT_MS,
        )
        return parser.parseFavoritesPage(raw)
    }

    private companion object {
        // Sequential pagination of 100 items/page can legitimately take a while.
        const val FAVORITES_TIMEOUT_MS = 180_000L
    }
}
