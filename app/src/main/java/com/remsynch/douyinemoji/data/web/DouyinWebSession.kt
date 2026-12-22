package com.remsynch.douyinemoji.data.web

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import com.remsynch.douyinemoji.BuildConfig
import com.remsynch.douyinemoji.core.error.WebBridgeException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.json.JSONObject
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import kotlin.coroutines.resume

sealed interface WebPageState {
    data class Loading(val url: String?) : WebPageState
    data class Ready(val url: String) : WebPageState
    data class Error(val url: String, val description: String) : WebPageState
}

/**
 * Owns the single WebView that holds the real Douyin web session.
 *
 * The bridge is injected after every page load and executes the signed API
 * calls in the page's own origin. That means cookies, TLS fingerprint and
 * `a_bogus` stay consistent with a real browser session, without copying any
 * credentials to native code.
 */
@SuppressLint("SetJavaScriptEnabled")
class DouyinWebSession(
    private val context: Context,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val pending = ConcurrentHashMap<String, CompletableDeferred<String>>()
    private val _pageState = MutableStateFlow<WebPageState>(WebPageState.Loading(null))
    private var scriptBundle: String? = null
    private var started = false
    private var injected = false

    val pageState: StateFlow<WebPageState> = _pageState.asStateFlow()

    val webView: WebView = WebView(context).apply {
        layoutParams = ViewGroup.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.MATCH_PARENT,
        )
        settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            loadWithOverviewMode = true
            useWideViewPort = true
            setSupportZoom(true)
            builtInZoomControls = true
            displayZoomControls = false
            mediaPlaybackRequiresUserGesture = false
            mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
            userAgentString = DouyinDefaults.WEB_USER_AGENT
        }
        if (BuildConfig.DEBUG) {
            WebView.setWebContentsDebuggingEnabled(true)
        }
        CookieManager.getInstance().setAcceptCookie(true)
        CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
        webChromeClient = android.webkit.WebChromeClient()
        addJavascriptInterface(
            DouyinJsBridge { requestId, payload -> resolveJs(requestId, payload) },
            DouyinDefaults.JS_BRIDGE_NAME,
        )
        webViewClient = object : WebViewClient() {
            override fun onPageStarted(view: WebView?, url: String?, favicon: android.graphics.Bitmap?) {
                injected = false
                failPending("页面已刷新，请重试")
                _pageState.value = WebPageState.Loading(url)
            }

            override fun onPageFinished(view: WebView?, url: String?) {
                val finishedUrl = url ?: return
                scope.launch {
                    val ok = injectBridge(finishedUrl)
                    _pageState.value = if (ok) {
                        WebPageState.Ready(finishedUrl)
                    } else {
                        WebPageState.Error(finishedUrl, "签名脚本注入失败")
                    }
                }
            }

            override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest): Boolean =
                handleUrl(request.url)

            @Deprecated("Deprecated in Java")
            override fun shouldOverrideUrlLoading(view: WebView?, url: String?): Boolean =
                url?.let { handleUrl(Uri.parse(it)) } ?: false
        }
    }

    fun loadHome(force: Boolean = false) {
        if (!force && started && isHomeOrigin(webView.url)) return
        started = true
        injected = false
        _pageState.value = WebPageState.Loading(DouyinDefaults.HOME_URL)
        webView.loadUrl(DouyinDefaults.HOME_URL)
    }

    /** Clears the WebView cookies and returns to the login page. */
    fun clearCookiesAndReload() {
        CookieManager.getInstance().removeAllCookies {
            scope.launch { loadHome(force = true) }
        }
        CookieManager.getInstance().flush()
    }

    /** Only open the header entry once per document, even if auth is checked again. */
    fun promptLogin() {
        if (!isHomeOrigin(webView.url)) return
        webView.evaluateJavascript(
            """
            (() => {
                if (location.origin !== 'https://www.douyin.com' || window.__emojiLoginPrompted) return;
                window.__emojiLoginPrompted = true;
                // The hidden WebView starts at 1 dp and the header may hydrate later.
                let retries = 20;
                function tryOpen() {
                    if (document.querySelector('[id^="douyin_login_comp_"]')) return;
                    const button = Array.from(document.querySelectorAll('header button')).find(
                        el => el.innerText.trim() === '登录' && el.offsetWidth &&
                            !el.disabled && el.getAttribute('aria-disabled') !== 'true'
                    );
                    if (!document.hidden && button) button.click();
                    else if (retries-- > 0) setTimeout(tryOpen, 300);
                }
                requestAnimationFrame(tryOpen);
            })();
            """.trimIndent(),
            null,
        )
    }

    fun webCanGoBack(): Boolean = webView.canGoBack()

    fun webGoBack() {
        if (webView.canGoBack()) webView.goBack()
    }

    /**
     * Ensures the hidden/visible WebView is on the Douyin origin and has the
     * bridge injected before any signed call is executed.
     */
    suspend fun ensureHomeReady(timeoutMs: Long = HOME_READY_TIMEOUT_MS) {
        withContext(Dispatchers.Main.immediate) {
            if (!isHomeOrigin(webView.url)) {
                loadHome(force = true)
            }
        }
        val terminal = withTimeout(timeoutMs) {
            pageState.filter { state ->
                (state is WebPageState.Ready && isHomeOrigin(state.url)) ||
                    state is WebPageState.Error
            }.first()
        }
        if (terminal is WebPageState.Error) {
            throw WebBridgeException("抖音网页加载失败：${terminal.description}")
        }
        if (!isHomeOrigin(webView.url)) {
            throw WebBridgeException("当前不在抖音网页版，请返回首页后重试")
        }
    }

    /**
     * Executes a JS expression that must evaluate to a Promise<string>. The
     * promise result is delivered back through the JavascriptInterface.
     */
    suspend fun awaitJs(
        promiseExpression: String,
        timeoutMs: Long = JS_TIMEOUT_MS,
    ): String = withContext(Dispatchers.Main.immediate) {
        if (!isHomeOrigin(webView.url)) {
            throw WebBridgeException("当前不在抖音网页版，请返回首页后重试")
        }
        if (!injected) {
            val restored = injectBridge(webView.url ?: DouyinDefaults.HOME_URL)
            if (!restored) throw WebBridgeException("签名脚本尚未加载，请刷新页面后重试")
        }
        val requestId = UUID.randomUUID().toString()
        val deferred = CompletableDeferred<String>()
        pending[requestId] = deferred
        val quotedId = JSONObject.quote(requestId)
        val script = """
            (function () {
              try {
                var promise = ($promiseExpression);
                if (!promise || typeof promise.then !== 'function') {
                  ${DouyinDefaults.JS_BRIDGE_NAME}.resolve($quotedId, JSON.stringify({ok:false,error:'bridge_not_ready'}));
                  return;
                }
                promise.then(function (value) {
                  ${DouyinDefaults.JS_BRIDGE_NAME}.resolve($quotedId, String(value));
                }).catch(function (error) {
                  ${DouyinDefaults.JS_BRIDGE_NAME}.resolve($quotedId, JSON.stringify({ok:false,error:String(error && error.message || error)}));
                });
              } catch (error) {
                ${DouyinDefaults.JS_BRIDGE_NAME}.resolve($quotedId, JSON.stringify({ok:false,error:String(error && error.message || error)}));
              }
            })();
        """.trimIndent()
        webView.evaluateJavascript(script, null)
        try {
            withTimeout(timeoutMs) { deferred.await() }
        } catch (timeout: TimeoutCancellationException) {
            throw WebBridgeException("抖音网页响应超时，请稍后重试")
        } finally {
            pending.remove(requestId)
        }
    }

    fun destroy() {
        failPending("应用已关闭")
        injected = false
        scope.cancel()
        runCatching {
            webView.removeJavascriptInterface(DouyinDefaults.JS_BRIDGE_NAME)
            webView.stopLoading()
            webView.destroy()
        }
    }

    private suspend fun injectBridge(url: String): Boolean {
        val scripts = loadScriptBundle()
        return suspendCancellableCoroutine { continuation ->
            val expression = scripts +
                "\n;Boolean(window.__douyinBridge && window.AbogusLib && window.AbogusLib.signParams);"
            webView.evaluateJavascript(expression) { value ->
                val ok = value == "true"
                injected = ok
                if (continuation.isActive) continuation.resume(ok)
            }
            continuation.invokeOnCancellation { /* evaluation already dispatched */ }
        }
    }

    private suspend fun loadScriptBundle(): String {
        scriptBundle?.let { return it }
        return withContext(Dispatchers.IO) {
            val signer = context.assets.open(DouyinDefaults.ASSET_SIGNER)
                .bufferedReader(Charsets.UTF_8)
                .use { it.readText() }
            val bridge = context.assets.open(DouyinDefaults.ASSET_BRIDGE)
                .bufferedReader(Charsets.UTF_8)
                .use { it.readText() }
            (signer + "\n" + bridge).also { scriptBundle = it }
        }
    }

    private fun resolveJs(requestId: String, payload: String) {
        pending.remove(requestId)?.complete(payload)
    }

    private fun failPending(reason: String) {
        val snapshot = pending.values.toList()
        pending.clear()
        snapshot.forEach { deferred ->
            deferred.completeExceptionally(WebBridgeException(reason))
        }
    }

    private fun handleUrl(uri: Uri): Boolean {
        val scheme = uri.scheme?.lowercase()
        if (scheme == "http" || scheme == "https") {
            val host = uri.host.orEmpty().lowercase()
            val allowed = host == "douyin.com" || host.endsWith(".douyin.com") ||
                host.endsWith(".bytedance.com") || host.endsWith(".snssdk.com")
            if (allowed) return false
            openExternal(uri)
            return true
        }
        openExternal(uri)
        return true
    }

    private fun openExternal(uri: Uri) {
        runCatching {
            context.startActivity(
                Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        }
    }

    private fun isHomeOrigin(url: String?): Boolean {
        if (url.isNullOrBlank()) return false
        return runCatching {
            val parsed = Uri.parse(url)
            parsed.scheme == "https" && parsed.host == DouyinDefaults.HOME_HOST
        }.getOrDefault(false)
    }

    companion object {
        private const val HOME_READY_TIMEOUT_MS = 45_000L
        private const val JS_TIMEOUT_MS = 35_000L
    }
}
