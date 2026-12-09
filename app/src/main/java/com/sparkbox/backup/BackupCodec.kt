package com.sparkbox.backup

import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * .spark 备份容器：
 * magic "SPAR"(4) | version(1) | salt(16) | iv(12) | ciphertext+tag
 * 密钥用 PBKDF2-HMAC-SHA256 210000 次派生，AES-256-GCM 加密。纯 JCE，可 JVM 单测。
 */
object BackupCodec {
    private val MAGIC = byteArrayOf(0x53, 0x50, 0x41, 0x52) // SPAR
    private const val VERSION: Byte = 1
    private const val SALT_BYTES = 16
    private const val IV_BYTES = 12
    private const val TAG_BITS = 128
    private const val ITERATIONS = 210_000
    private const val KEY_BITS = 256
    private const val HEADER_BYTES = 4 + 1 + SALT_BYTES + IV_BYTES

    private val random = SecureRandom()

    fun encode(payload: ByteArray, password: CharArray): ByteArray {
        val salt = ByteArray(SALT_BYTES).also { random.nextBytes(it) }
        val key = deriveKey(password, salt)
        val iv = ByteArray(IV_BYTES).also { random.nextBytes(it) }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(TAG_BITS, iv))
        val ciphertext = cipher.doFinal(payload)
        val out = ByteArray(HEADER_BYTES + ciphertext.size)
        System.arraycopy(MAGIC, 0, out, 0, MAGIC.size)
        out[4] = VERSION
        System.arraycopy(salt, 0, out, 5, SALT_BYTES)
        System.arraycopy(iv, 0, out, 5 + SALT_BYTES, IV_BYTES)
        System.arraycopy(ciphertext, 0, out, HEADER_BYTES, ciphertext.size)
        return out
    }

    fun decode(blob: ByteArray, password: CharArray): ByteArray {
        require(blob.size > HEADER_BYTES) { "备份文件不完整" }
        require(blob[0] == MAGIC[0] && blob[1] == MAGIC[1] && blob[2] == MAGIC[2] && blob[3] == MAGIC[3]) {
            "不是火花盒备份文件"
        }
        require(blob[4] == VERSION) { "备份版本不支持：" + blob[4] }
        val salt = blob.copyOfRange(5, 5 + SALT_BYTES)
        val iv = blob.copyOfRange(5 + SALT_BYTES, HEADER_BYTES)
        val ciphertext = blob.copyOfRange(HEADER_BYTES, blob.size)
        val key = deriveKey(password, salt)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(TAG_BITS, iv))
        return cipher.doFinal(ciphertext)
    }

    private fun deriveKey(password: CharArray, salt: ByteArray): SecretKeySpec {
        val spec = PBEKeySpec(password, salt, ITERATIONS, KEY_BITS)
        try {
            val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
            val key = factory.generateSecret(spec)
            return SecretKeySpec(key.encoded, "AES")
        } finally {
            spec.clearPassword()
        }
    }
}
