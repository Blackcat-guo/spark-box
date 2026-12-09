package com.sparkbox.backup

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BackupCodecTest {

    @Test
    fun roundTripWithCorrectPassword() {
        val payload = "账号A cookie、账号B cookie、绑定关系".toByteArray(Charsets.UTF_8)
        val blob = BackupCodec.encode(payload, "correct horse".toCharArray())
        val decoded = BackupCodec.decode(blob, "correct horse".toCharArray())
        assertArrayEquals(payload, decoded)
    }

    @Test
    fun wrongPasswordThrows() {
        val blob = BackupCodec.encode("data".toByteArray(), "right".toCharArray())
        var failed = false
        try {
            BackupCodec.decode(blob, "wrong".toCharArray())
        } catch (e: Exception) {
            failed = true
        }
        assertTrue("错误口令必须抛异常", failed)
    }

    @Test
    fun badMagicThrows() {
        val blob = BackupCodec.encode("data".toByteArray(), "pw".toCharArray())
        blob[0] = 0x00
        var failed = false
        try {
            BackupCodec.decode(blob, "pw".toCharArray())
        } catch (e: IllegalArgumentException) {
            failed = true
        }
        assertTrue(failed)
    }

    @Test
    fun emptyPayloadRoundTrip() {
        val blob = BackupCodec.encode(ByteArray(0), "pw".toCharArray())
        val decoded = BackupCodec.decode(blob, "pw".toCharArray())
        assertEquals(0, decoded.size)
    }

    @Test
    fun truncatedBlobThrows() {
        var failed = false
        try {
            BackupCodec.decode(ByteArray(10), "pw".toCharArray())
        } catch (e: IllegalArgumentException) {
            failed = true
        }
        assertTrue(failed)
    }

    @Test
    fun wrongVersionThrows() {
        val blob = BackupCodec.encode("data".toByteArray(), "pw".toCharArray())
        blob[4] = 9
        var failed = false
        try {
            BackupCodec.decode(blob, "pw".toCharArray())
        } catch (e: IllegalArgumentException) {
            failed = true
        }
        assertTrue(failed)
    }

    @Test
    fun headerLayoutIsStable() {
        val blob = BackupCodec.encode(ByteArray(1), "pw".toCharArray())
        assertEquals('S'.code.toByte(), blob[0])
        assertEquals('P'.code.toByte(), blob[1])
        assertEquals('A'.code.toByte(), blob[2])
        assertEquals('R'.code.toByte(), blob[3])
        assertEquals(1.toByte(), blob[4])
        // header 33 字节 + 1 字节明文 + 16 字节 GCM tag
        assertEquals(33 + 1 + 16, blob.size)
    }
}
