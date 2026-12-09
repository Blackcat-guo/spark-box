package com.sparkbox.diag

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DiagReportTest {

    @Test
    fun masksCookieHeaderValues() {
        val text = "请求失败 Cookie: sessionid=abc123; ttwid=xyz; sid_guard=guard-value"
        val masked = CrashLogger.sanitize(text)
        assertFalse(masked.contains("abc123"))
        assertFalse(masked.contains("xyz"))
        assertFalse(masked.contains("guard-value"))
        assertTrue(masked.contains("Cookie"))
    }

    @Test
    fun masksTokenFields() {
        val masked = CrashLogger.sanitize("authorization=Bearer-secret token: abcdef")
        assertFalse(masked.contains("Bearer-secret"))
        assertFalse(masked.contains("abcdef"))
    }

    @Test
    fun masksPhoneNumbers() {
        val text = "联系号码 13812345678，另一个 19900001111"
        val masked = CrashLogger.sanitize(text)
        assertFalse(masked.contains("13812345678"))
        assertFalse(masked.contains("19900001111"))
    }

    @Test
    fun keepsNormalText() {
        assertEquals("今天火花已续", CrashLogger.sanitize("今天火花已续"))
    }
}
