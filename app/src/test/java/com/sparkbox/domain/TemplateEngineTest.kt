package com.sparkbox.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TemplateEngineTest {

    @Test
    fun replacesKnownVariables() {
        val out = TemplateEngine.render(
            "今天是{date}，第{days}天，{nickname}，{time}",
            mapOf("date" to "12月10日", "days" to "7", "nickname" to "小火", "time" to "09:00")
        )
        assertEquals("今天是12月10日，第7天，小火，09:00", out)
    }

    @Test
    fun unknownVariableIsKept() {
        assertEquals("你好{unknown}", TemplateEngine.render("你好{unknown}", emptyMap()))
    }

    @Test
    fun missingKnownVariableIsKept() {
        assertEquals("今天是{date}", TemplateEngine.render("今天是{date}", emptyMap()))
    }

    @Test
    fun longMessageIsTruncated() {
        val out = TemplateEngine.render("a".repeat(60), emptyMap())
        assertEquals(TemplateEngine.MAX_MESSAGE_CHARS, out.length)
        assertEquals("a".repeat(50), out)
    }

    @Test(expected = IllegalArgumentException::class)
    fun emptyListThrows() {
        TemplateEngine.pickRandom(emptyList())
    }

    @Test
    fun singleTemplateReturnsIt() {
        assertEquals("唯一", TemplateEngine.pickRandom(listOf("唯一")) { 0.99 })
    }

    @Test
    fun randomSelectionUsesInjectedValue() {
        val templates = listOf("甲", "乙", "丙")
        assertEquals("甲", TemplateEngine.pickRandom(templates) { 0.0 })
        assertEquals("乙", TemplateEngine.pickRandom(templates) { 0.5 })
        assertEquals("丙", TemplateEngine.pickRandom(templates) { 0.99 })
    }

    @Test
    fun randomUpperBoundNeverOverflows() {
        val templates = listOf("甲", "乙")
        val picked = TemplateEngine.pickRandom(templates) { 1.0 }
        assertTrue(picked == "甲" || picked == "乙")
    }
}
