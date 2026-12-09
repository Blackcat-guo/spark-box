package com.sparkbox.security

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey

class AccountCipherTest {

    private val key: SecretKey = KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()
    private val cipher = AccountCipher(keySupplier = { key }, persistent = false)

    @Test
    fun roundTrip() {
        val cookie = "sessionid=abc123; uid=42; 中文=值"
        val blob = cipher.encryptCookie(cookie, slot = 0)
        assertEquals(cookie, cipher.decryptCookie(blob, slot = 0))
    }

    @Test
    fun differentSlotsCannotDecryptEachOther() {
        val blob = cipher.encryptCookie("sessionid=slot0-secret", slot = 0)
        var failed = false
        try {
            cipher.decryptCookie(blob, slot = 1)
        } catch (e: Exception) {
            failed = true
        }
        assertTrue("A 槽密文不应在 B 槽解开", failed)
    }

    @Test
    fun sameSlotCanDecrypt() {
        val blob = cipher.encryptCookie("sessionid=xyz", slot = 1)
        assertEquals("sessionid=xyz", cipher.decryptCookie(blob, slot = 1))
    }

    @Test
    fun ciphertextDiffersFromPlaintext() {
        val cookie = "sessionid=secret-value"
        val blob = cipher.encryptCookie(cookie, slot = 0)
        assertFalse(cookie.toByteArray(Charsets.UTF_8).contentEquals(blob))
        // 12 字节 IV + 明文长度 + 16 字节 GCM tag
        assertEquals(12 + cookie.toByteArray(Charsets.UTF_8).size + 16, blob.size)
    }

    @Test
    fun freshIvEachTime() {
        val a = cipher.encryptCookie("same", slot = 0)
        val b = cipher.encryptCookie("same", slot = 0)
        assertFalse(a.contentEquals(b))
    }
}
