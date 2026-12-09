package com.sparkbox.security

import javax.crypto.SecretKey

/**
 * Cookie 的加解密出口。AAD 固定为 account:<slot>，保证 A 槽密文无法在 B 槽解开。
 * keySupplier 由调用方提供（生产环境走 KeystoreKeys，单测注入固定 SecretKey）。
 */
class AccountCipher(
    private val keySupplier: () -> SecretKey,
    val persistent: Boolean
) {
    fun encryptCookie(text: String, slot: Int): ByteArray =
        CryptoBox.encrypt(keySupplier(), text.toByteArray(Charsets.UTF_8), aad(slot))

    fun decryptCookie(blob: ByteArray, slot: Int): String =
        String(CryptoBox.decrypt(keySupplier(), blob, aad(slot)), Charsets.UTF_8)

    private fun aad(slot: Int): ByteArray = ("account:" + slot.toString()).toByteArray(Charsets.UTF_8)
}
