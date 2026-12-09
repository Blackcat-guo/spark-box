package com.sparkbox.webview

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DouyinDomScriptTest {

    @Test
    fun parsesConversationArray() {
        val json = "[{\"id\":\"c1\",\"name\":\"小明\",\"avatar\":\"https://a/b.png\"},{\"id\":\"c2\",\"name\":\"小红\",\"avatar\":\"\"}]"
        val result = DouyinDomScript.parseConversations(json)
        assertEquals(2, result.size)
        assertEquals("c1", result[0].id)
        assertEquals("小明", result[0].name)
        assertEquals("https://a/b.png", result[0].avatar)
        assertEquals("", result[1].avatar)
    }

    @Test
    fun emptyArrayReturnsEmpty() {
        assertEquals(emptyList<DouyinDomScript.Conversation>(), DouyinDomScript.parseConversations("[]"))
    }

    @Test
    fun blankOrBadJsonReturnsEmpty() {
        assertEquals(emptyList<DouyinDomScript.Conversation>(), DouyinDomScript.parseConversations(""))
        assertEquals(emptyList<DouyinDomScript.Conversation>(), DouyinDomScript.parseConversations("not json"))
        assertEquals(emptyList<DouyinDomScript.Conversation>(), DouyinDomScript.parseConversations("{\"a\":1}"))
    }

    @Test
    fun skipsRowsWithoutName() {
        val json = "[{\"id\":\"c1\",\"name\":\"\"},{\"id\":\"c2\",\"name\":\"有名字\"}]"
        val result = DouyinDomScript.parseConversations(json)
        assertEquals(1, result.size)
        assertEquals("c2", result[0].id)
    }

    @Test
    fun parsesEvidenceMap() {
        val map = DouyinDomScript.parseEvidence("{\"chat_ready\":\"true\",\"echo\":\"true\",\"rate_limit\":\"false\"}")
        assertEquals("true", map["chat_ready"])
        assertEquals("true", map["echo"])
        assertEquals("false", map["rate_limit"])
    }

    @Test
    fun badEvidenceReturnsEmptyMap() {
        assertTrue(DouyinDomScript.parseEvidence("bad").isEmpty())
        assertTrue(DouyinDomScript.parseEvidence("").isEmpty())
        assertTrue(DouyinDomScript.parseEvidence("[]").isEmpty())
    }

    @Test
    fun scriptsContainKeySelectors() {
        val collect = DouyinDomScript.collectConversationsScript()
        assertTrue(collect.contains(DouyinDomScript.SAAS_ROW))
        assertTrue(collect.contains(DouyinDomScript.LEGACY_ROW))
        assertTrue(collect.contains(DouyinDomScript.SAAS_TITLE))
        val send = DouyinDomScript.sendMessageScript("早安")
        assertTrue(send.contains(DouyinDomScript.SAAS_INPUT))
        assertTrue(send.contains("__sparkboxSendResult"))
        assertTrue(send.contains("早安"))
    }

    @Test
    fun chatUrlIsDouyinChat() {
        assertEquals("https://www.douyin.com/chat", DouyinDomScript.CHAT_URL)
    }
}
