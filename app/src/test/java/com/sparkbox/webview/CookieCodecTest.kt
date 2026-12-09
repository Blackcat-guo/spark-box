package com.sparkbox.webview

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CookieCodecTest {

    @Test
    fun parsesMultiplePairs() {
        val pairs = CookieCodec.parseCookieHeader("sid=abc; uid=42; ttwid=xyz")
        assertEquals(listOf("sid" to "abc", "uid" to "42", "ttwid" to "xyz"), pairs)
    }

    @Test
    fun parsesEmptyValue() {
        val pairs = CookieCodec.parseCookieHeader("a=; b=2")
        assertEquals(listOf("a" to "", "b" to "2"), pairs)
    }

    @Test
    fun trimsSpacesAroundPairs() {
        val pairs = CookieCodec.parseCookieHeader("  a = 1 ;  b=2  ")
        assertEquals(listOf("a" to "1", "b" to "2"), pairs)
    }

    @Test
    fun roundTrip() {
        val header = "sid=abc; uid=42"
        val pairs = CookieCodec.parseCookieHeader(header)
        assertEquals(header, CookieCodec.toCookieHeader(pairs))
    }

    @Test
    fun maskHidesAllValues() {
        val header = "sessionid=super-secret; uid=42; ttwid=another-secret"
        val masked = CookieCodec.maskCookie(header)
        assertTrue(masked.contains("sessionid=***"))
        assertTrue(masked.contains("uid=***"))
        assertFalse(masked.contains("super-secret"))
        assertFalse(masked.contains("another-secret"))
        assertFalse(masked.contains("42"))
    }

    @Test
    fun emptyHeaderReturnsEmpty() {
        assertEquals(emptyList<Pair<String, String>>(), CookieCodec.parseCookieHeader(""))
        assertEquals("", CookieCodec.toCookieHeader(emptyList()))
        assertEquals("", CookieCodec.maskCookie(""))
    }

    @Test
    fun skipsMalformedSegments() {
        val pairs = CookieCodec.parseCookieHeader("good=1; malformed; =nokey; also=2")
        assertEquals(listOf("good" to "1", "also" to "2"), pairs)
    }
}
