package com.sparkbox.domain

import com.sparkbox.webview.DouyinDomScript

/** 聊天页状态：登录态、页面就绪与登录提示。 */
data class ChatPageState(
    val loggedIn: Boolean,
    val chatReady: Boolean,
    val loginHint: String? = null
)

/** 打开会话后的身份校验结果。 */
data class SelectOutcome(
    val matchedId: String?,
    val matchedTitle: String?
)

/** 发送结果与页面回传证据。 */
data class SendOutcome(
    val status: SendStatus,
    val evidence: String = ""
)

/**
 * 发送引擎与 WebView 之间的唯一接口。生产实现由 WebSessionGateway（Task 14 接入），
 * 单测用内存 Fake，避免在 JVM 里启动 WebView。
 */
interface SessionGateway {
    suspend fun clearSession()
    suspend fun injectCookies(cookies: List<Pair<String, String>>)
    suspend fun loadChatPage(): ChatPageState
    suspend fun listConversations(): List<DouyinDomScript.Conversation>
    suspend fun selectConversation(conversationId: String): SelectOutcome
    suspend fun sendMessage(conversationId: String, text: String): SendOutcome
    suspend fun captureCookies(): List<Pair<String, String>>
}
