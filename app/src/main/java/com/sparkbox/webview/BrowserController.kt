package com.sparkbox.webview

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.webkit.CookieManager
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebStorage
import android.webkit.WebView
import android.webkit.WebViewClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.coroutines.resume

/**
 * WebView 的生命周期与线程封装：所有 WebView 操作切到主线程，
 * 登录、发送引擎只通过本类能力访问页面，不直接触碰 WebView。
 */
class BrowserController(context: Context) {

    val webView: WebView
    private val mainHandler = Handler(Looper.getMainLooper())

    init {
        WebViewFactory.requireMainThread()
        webView = WebView(context)
        WebViewFactory.configure(webView)
    }

    /** 注入 Cookie（domain=.douyin.com）并加载 url，等待主文档加载完成。 */
    suspend fun load(url: String, cookies: List<Pair<String, String>> = emptyList()): Boolean =
        withContext(Dispatchers.Main) {
            injectCookiesOnMain(cookies)
            suspendCancellableCoroutine { cont ->
                val settled = AtomicBoolean(false)
                webView.webViewClient = object : WebViewClient() {
                    override fun onPageFinished(view: WebView?, finishedUrl: String?) {
                        if (settled.compareAndSet(false, true)) {
                            // SPA 首屏渲染留出一点时间，避免 onPageFinished 后立刻取 DOM 为空。
                            mainHandler.postDelayed({
                                if (cont.isActive) cont.resume(true)
                            }, 800)
                        }
                    }

                    override fun onReceivedError(
                        view: WebView?,
                        request: WebResourceRequest?,
                        error: WebResourceError?
                    ) {
                        if (request?.isForMainFrame == true && settled.compareAndSet(false, true)) {
                            if (cont.isActive) cont.resume(false)
                        }
                    }
                }
                webView.loadUrl(url)
                cont.invokeOnCancellation { webView.stopLoading() }
            }
        }

    suspend fun injectCookies(cookies: List<Pair<String, String>>) = withContext(Dispatchers.Main) {
        injectCookiesOnMain(cookies)
    }

    private fun injectCookiesOnMain(cookies: List<Pair<String, String>>) {
        val manager = CookieManager.getInstance()
        manager.setAcceptCookie(true)
        cookies.forEach { (name, value) ->
            manager.setCookie("https://www.douyin.com", "$name=$value; domain=.douyin.com; path=/")
        }
        manager.flush()
    }

    suspend fun cookiesFor(url: String): List<Pair<String, String>> = withContext(Dispatchers.Main) {
        CookieCodec.parseCookieHeader(CookieManager.getInstance().getCookie(url).orEmpty())
    }

    /** 执行 JS，返回解析后的字符串结果；页面无返回值或 "null" 时返回 null。 */
    suspend fun eval(script: String): String? = withContext(Dispatchers.Main) {
        suspendCancellableCoroutine { cont ->
            webView.evaluateJavascript(script) { value ->
                if (cont.isActive) cont.resume(decodeJavascriptValue(value))
            }
        }
    }

    /** 清掉 Cookie 与 WebStorage，确保切换账号不串号。 */
    suspend fun clearStorage() = withContext(Dispatchers.Main) {
        suspendCancellableCoroutine<Unit> { cont ->
            CookieManager.getInstance().removeAllCookies {
                WebStorage.getInstance().deleteAllData()
                webView.clearCache(true)
                webView.clearHistory()
                webView.clearFormData()
                if (cont.isActive) cont.resume(Unit)
            }
        }
    }

    /** 抓取 localStorage 快照；失败返回空 Map。 */
    suspend fun saveLocalStorage(): Map<String, String> {
        val json = eval(SAVE_LOCAL_STORAGE_SCRIPT) ?: return emptyMap()
        return try {
            Json.parseToJsonElement(json).jsonObject.mapValues { (_, value) ->
                value.jsonPrimitive.contentOrNull.orEmpty()
            }
        } catch (e: Exception) {
            emptyMap()
        }
    }

    suspend fun destroy() = withContext(Dispatchers.Main) {
        webView.webViewClient = WebViewClient()
        webView.loadUrl("about:blank")
        webView.destroy()
    }

    private fun decodeJavascriptValue(value: String?): String? {
        if (value == null || value == "null") return null
        return try {
            val element = Json.parseToJsonElement(value)
            if (element is JsonPrimitive) element.contentOrNull else value
        } catch (e: Exception) {
            value
        }
    }

    companion object {
        private const val SAVE_LOCAL_STORAGE_SCRIPT = """
(function(){
  try {
    var out = {};
    for (var i = 0; i < localStorage.length; i++) {
      var key = localStorage.key(i);
      out[key] = localStorage.getItem(key);
    }
    return JSON.stringify(out);
  } catch (e) { return '{}'; }
})();
"""
    }
}
