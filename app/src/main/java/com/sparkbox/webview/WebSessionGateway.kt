package com.sparkbox.webview

import android.content.Context
import com.sparkbox.domain.ChatPageState
import com.sparkbox.domain.ResultJudge
import com.sparkbox.domain.SelectOutcome
import com.sparkbox.domain.SendOutcome
import com.sparkbox.domain.SessionGateway
import com.sparkbox.domain.SendStatus
import com.sparkbox.webview.DouyinDomScript.Conversation
import kotlinx.coroutines.delay

/**
 * SessionGateway 的生产实现：用单个 WebView 顺序加载 douyin.com/chat。
 * 所有 WebView 调用都被 BrowserController 切到主线程，调用方可在后台协程里使用。
 */
class WebSessionGateway(context: Context) : SessionGateway {

    private val browser = BrowserController(context)

    /** 供 LoginScreen 用 AndroidView 挂载同一个 WebView。 */
    val webView get() = browser.webView

    override suspend fun clearSession() = browser.clearStorage()

    override suspend fun injectCookies(cookies: List<Pair<String, String>>) =
        browser.injectCookies(cookies)

    override suspend fun loadChatPage(): ChatPageState {
        if (!browser.load(DouyinDomScript.CHAT_URL)) {
            return ChatPageState(loggedIn = false, chatReady = false, loginHint = "聊天页加载失败")
        }
        val ready = LoginFlow.isChatReady(browser)
        val hint = LoginFlow.detectLoginHint(browser)
        val cookies = LoginFlow.captureCookies(browser)
        val loggedIn = LoginFlow.isLoggedIn(ready, cookies)
        return ChatPageState(loggedIn = loggedIn, chatReady = ready, loginHint = hint)
    }

    override suspend fun listConversations(): List<Conversation> {
        val json = browser.eval(DouyinDomScript.collectConversationsScript()) ?: return emptyList()
        return DouyinDomScript.parseConversations(json)
    }

    override suspend fun selectConversation(conversationId: String): SelectOutcome {
        val json = browser.eval(DouyinDomScript.selectConversationScript(conversationId))
            ?: return SelectOutcome(null, null)
        val clicked = DouyinDomScript.parseEvidence(json)
        val clickedId = clicked["matched_id"]?.takeIf { it.isNotBlank() }
        val clickedTitle = clicked["matched_title"]?.takeIf { it.isNotBlank() }
        if (clickedId == null) return SelectOutcome(null, clickedTitle)

        // 给聊天页切换会话与 React 渲染留出时间，再读一次身份。
        delay(1200)
        val activeJson = browser.eval(DouyinDomScript.readActiveConversationScript()) ?: ""
        val active = DouyinDomScript.parseEvidence(activeJson)
        val activeId = active["id"]?.takeIf { it.isNotBlank() } ?: clickedId
        val activeTitle = active["title"]?.takeIf { it.isNotBlank() } ?: clickedTitle
        return SelectOutcome(activeId, activeTitle)
    }

    override suspend fun sendMessage(conversationId: String, text: String): SendOutcome {
        var evidence = browser.eval(DouyinDomScript.sendMessageScript(text)) ?: ""
        val deadline = System.currentTimeMillis() + SEND_TIMEOUT_MS
        while (System.currentTimeMillis() < deadline) {
            val fields = DouyinDomScript.parseEvidence(evidence)
            if (fields["echo"] == "true" || fields["rate_limit"] == "true" ||
                !fields["login_hint"].isNullOrBlank()
            ) {
                break
            }
            delay(500)
            evidence = browser.eval(DouyinDomScript.readSendResultScript()) ?: evidence
        }
        val normalized = DouyinDomScript.parseEvidence(evidence)
            .entries
            .joinToString(";") { (key, value) -> key + "=" + value }
        return SendOutcome(ResultJudge.judge(normalized, text), evidence)
    }

    override suspend fun captureCookies(): List<Pair<String, String>> =
        LoginFlow.captureCookies(browser)

    suspend fun destroy() = browser.destroy()

    companion object {
        private const val SEND_TIMEOUT_MS = 12_000L
    }
}
