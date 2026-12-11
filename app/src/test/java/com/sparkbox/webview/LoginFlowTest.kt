package com.sparkbox.webview

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LoginFlowTest {

    @Test
    fun detectsLoginKeywords() {
        assertTrue(LoginFlow.containsLoginHint("请先登录后使用"))
        assertTrue(LoginFlow.containsLoginHint("打开抖音 App 扫码登录"))
        assertTrue(LoginFlow.containsLoginHint("请完成安全验证"))
        assertTrue(LoginFlow.containsLoginHint("输入验证码"))
        assertFalse(LoginFlow.containsLoginHint("今天天气不错"))
    }

    @Test
    fun returnsFirstHintLine() {
        val text = "欢迎\n请先登录\n扫码登录"
        assertEquals("请先登录", LoginFlow.detectLoginHint(text))
        assertNull(LoginFlow.detectLoginHint("正常聊天页面"))
    }

    @Test
    fun loginCookieDetection() {
        assertTrue(LoginFlow.hasLoginCookie(listOf("sessionid" to "abc")))
        assertTrue(LoginFlow.hasLoginCookie(listOf("SID_GUARD" to "x").map { it.first.lowercase() to it.second }))
        assertTrue(LoginFlow.hasLoginCookie(listOf("sid_guard" to "x", "ttwid" to "y")))
        assertFalse(LoginFlow.hasLoginCookie(listOf("ttwid" to "y")))
        assertFalse(LoginFlow.hasLoginCookie(listOf("sessionid" to "")))
        assertFalse(LoginFlow.hasLoginCookie(emptyList()))
    }

    @Test
    fun cookieHeaderPrecheck() {
        assertTrue(LoginFlow.isLoginCookieHeader("sessionid=abc; ttwid=xyz"))
        assertTrue(LoginFlow.isLoginCookieHeader("sid_guard=xyz; other=1"))
        assertFalse(LoginFlow.isLoginCookieHeader("ttwid=xyz; other=1"))
        assertFalse(LoginFlow.isLoginCookieHeader(""))
        assertFalse(LoginFlow.isLoginCookieHeader("sessionid=; ttwid=xyz"))
    }

    @Test
    fun loggedInRequiresBothReadyAndCookie() {
        assertTrue(LoginFlow.isLoggedIn(true, listOf("sessionid" to "abc")))
        assertFalse(LoginFlow.isLoggedIn(false, listOf("sessionid" to "abc")))
        assertFalse(LoginFlow.isLoggedIn(true, listOf("ttwid" to "abc")))
    }

    @Test
    fun parsesProfile() {
        val profile = LoginFlow.parseProfile("{\"nickname\":\"小火\",\"avatar\":\"https://a/b.png\"}")
        assertEquals("小火", profile.nickname)
        assertEquals("https://a/b.png", profile.avatarUrl)
    }

    @Test
    fun badProfileReturnsEmpty() {
        assertEquals("", LoginFlow.parseProfile(null).nickname)
        assertEquals("", LoginFlow.parseProfile("bad").nickname)
        assertEquals("", LoginFlow.parseProfile("[]").nickname)
    }
}
