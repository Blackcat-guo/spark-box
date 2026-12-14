package com.sparkbox.webview

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/**
 * 登录检测与 Cookie 抓取。纯判定函数与 WebView 操作分离，纯 JVM 可测。
 */
object LoginFlow {

    data class Profile(val nickname: String, val avatarUrl: String)

    private val LOGIN_KEYWORDS = listOf("登录", "扫码", "验证码", "安全验证", "身份验证", "请先登录")
    /**
     * 真正的登录态 Cookie。**不能包含 passport_csrf_token**：
     * 那是匿名访问也会下发的 CSRF 令牌，用它判断会出现「没扫码就显示已登录」。
     */
    private val LOGIN_COOKIE_NAMES = setOf(
        "sessionid", "sessionid_ss", "sid_guard", "sid_tt"
    )

    /** 页面文本是否含登录/验证特征。 */
    fun containsLoginHint(text: String): Boolean = LOGIN_KEYWORDS.any { text.contains(it) }

    /** Cookie 列表是否含抖音登录态 Cookie（值非空）。 */
    fun hasLoginCookie(cookies: List<Pair<String, String>>): Boolean =
        cookies.any { (name, value) -> name in LOGIN_COOKIE_NAMES && value.isNotBlank() }

    /** 一段 Cookie 头文本是否含登录态字段，用于 Cookie 导入前的离线预检。 */
    fun isLoginCookieHeader(header: String): Boolean =
        hasLoginCookie(CookieCodec.parseCookieHeader(header))

    /** 纯判定：聊天页就绪且登录态 Cookie 存在才算已登录。 */
    fun isLoggedIn(chatReady: Boolean, cookies: List<Pair<String, String>>): Boolean =
        chatReady && hasLoginCookie(cookies)

    /** 从页面文本提取一条登录提示；无特征返回 null。 */
    fun detectLoginHint(text: String): String? =
        text.lineSequence()
            .map { it.trim() }
            .firstOrNull { it.isNotEmpty() && containsLoginHint(it) }

    /** 只判断聊天页是否就绪，不要求 Cookie。 */
    suspend fun isChatReady(browser: BrowserController): Boolean =
        browser.eval(CHAT_READY_SCRIPT)?.trim() == "true"

    suspend fun isLoggedIn(browser: BrowserController): Boolean =
        isLoggedIn(isChatReady(browser), browser.cookiesFor(DouyinDomScript.CHAT_URL))

    suspend fun detectLoginHint(browser: BrowserController): String? {
        val text = browser.eval("(document.body ? document.body.innerText : '')") ?: return null
        return detectLoginHint(text)
    }

    suspend fun captureCookies(browser: BrowserController): List<Pair<String, String>> =
        browser.cookiesFor(DouyinDomScript.CHAT_URL)

    /**
     * Cookie 导入校验：清空后注入 Cookie 并打开聊天页，页面就绪且登录态有效才算通过。
     * 服务端可能下发新 Cookie，因此校验后应由调用方重新 captureCookies。
     */
    suspend fun verifyCookies(browser: BrowserController, cookies: List<Pair<String, String>>): Boolean {
        browser.clearStorage()
        browser.injectCookies(cookies)
        val loaded = browser.load(DouyinDomScript.CHAT_URL)
        return loaded && isLoggedIn(browser)
    }

    suspend fun captureProfile(browser: BrowserController): Profile =
        parseProfile(browser.eval(PROFILE_SCRIPT))

    fun parseProfile(json: String?): Profile {
        if (json.isNullOrBlank()) return Profile("", "")
        return try {
            val obj = Json.parseToJsonElement(json).jsonObject
            Profile(
                nickname = obj["nickname"]?.jsonPrimitive?.contentOrNull.orEmpty().trim(),
                avatarUrl = obj["avatar"]?.jsonPrimitive?.contentOrNull.orEmpty().trim()
            )
        } catch (e: Exception) {
            Profile("", "")
        }
    }

    private const val CHAT_READY_SCRIPT = """
(function(){
  try {
    var app = document.querySelector('#sub-app');
    if (!app) return 'false';
    var row = app.querySelector('[data-e2e="conversation-item"]');
    var input = app.querySelector('[data-e2e="msg-input"]');
    return (row || input) ? 'true' : 'false';
  } catch (e) { return 'false'; }
})();
"""

    private const val PROFILE_SCRIPT = """
(function(){
  try {
    var img = document.querySelector('#sub-app img[src]') || document.querySelector('img[src*="aweme-avatar"]');
    var nameEl = document.querySelector('[class*="nickname"], [class*="Nickname"], [class*="userName"], [class*="UserName"]');
    return JSON.stringify({
      nickname: nameEl && nameEl.textContent ? nameEl.textContent.trim() : '',
      avatar: img ? (img.getAttribute('src') || '') : ''
    });
  } catch (e) { return '{}'; }
})();
"""
}
