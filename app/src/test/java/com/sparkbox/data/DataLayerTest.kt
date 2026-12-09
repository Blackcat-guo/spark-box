package com.sparkbox.data

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** 纯 JVM 测试：不启动 Room，只验证 ByteArray 转换器的往返。 */
class DataLayerTest {

    private val converters = Converters()

    @Test
    fun byteArrayRoundTrip() {
        val original = byteArrayOf(0, 1, 2, 127, -1, -128, 42)
        val encoded = converters.fromBytes(original)!!
        val decoded = converters.toBytes(encoded)!!
        assertArrayEquals(original, decoded)
    }

    @Test
    fun nullRoundTrip() {
        assertNull(converters.fromBytes(null))
        assertNull(converters.toBytes(null))
    }

    @Test
    fun emptyArrayRoundTrip() {
        val decoded = converters.toBytes(converters.fromBytes(ByteArray(0)))
        assertArrayEquals(ByteArray(0), decoded)
    }

    @Test
    fun utf8TextRoundTrip() {
        val text = "{\"cookie\":\"sessionid=abc; 中文\"}"
        val bytes = text.toByteArray(Charsets.UTF_8)
        val decoded = converters.toBytes(converters.fromBytes(bytes))!!
        assertEquals(text, String(decoded, Charsets.UTF_8))
    }

    @Test
    fun encodedValueIsBase64Text() {
        val encoded = converters.fromBytes(byteArrayOf(1, 2, 3))!!
        assertEquals("AQID", encoded)
    }
}
