package com.sparkbox.security

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyPermanentlyInvalidatedException
import android.security.keystore.KeyProperties
import android.security.keystore.StrongBoxUnavailableException
import java.security.KeyStore
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey

/**
 * Android Keystore 里的 AES-256-GCM 密钥。
 *
 * 主线程只允许 allowSlowWork=false 的快路径：不生成、不探测，缺 key 抛 KeyMissingException；
 * 后台传 allowSlowWork=true，才会做 GCM 探测、永久失效时删 alias 重建，以及首次生成（StrongBox 失败回落 TEE）。
 */
object KeystoreKeys {
    private const val PROVIDER = "AndroidKeyStore"
    private const val KEY_SIZE = 256

    class KeyMissingException(message: String) : IllegalStateException(message)

    fun isUsable(alias: String): Boolean = try {
        secretKey(alias, allowSlowWork = false)
        true
    } catch (e: Exception) {
        false
    }

    @Synchronized
    fun secretKey(alias: String, allowSlowWork: Boolean): SecretKey {
        val existing = readExisting(alias)
        if (existing != null) {
            return if (allowSlowWork) probeOrRebuild(alias, existing) else existing
        }
        if (!allowSlowWork) {
            throw KeyMissingException("密钥尚未生成（" + alias + "），将在后台预热")
        }
        return generate(alias)
    }

    private fun readExisting(alias: String): SecretKey? {
        val keyStore = KeyStore.getInstance(PROVIDER).apply { load(null) }
        return (keyStore.getEntry(alias, null) as? KeyStore.SecretKeyEntry)?.secretKey
    }

    private fun probeOrRebuild(alias: String, key: SecretKey): SecretKey {
        return try {
            val probe = CryptoBox.encrypt(key, byteArrayOf(0x5A))
            CryptoBox.decrypt(key, probe)
            key
        } catch (e: KeyPermanentlyInvalidatedException) {
            delete(alias)
            generate(alias)
        } catch (e: Exception) {
            throw IllegalStateException("密钥校验失败（" + alias + "）：" + e.message, e)
        }
    }

    private fun generate(alias: String): SecretKey {
        return try {
            doGenerate(alias, strongBox = true)
        } catch (e: Exception) {
            val strongBoxUnavailable = e is StrongBoxUnavailableException ||
                e.cause is StrongBoxUnavailableException ||
                e.message?.contains("StrongBox", ignoreCase = true) == true
            if (strongBoxUnavailable) doGenerate(alias, strongBox = false) else throw e
        }
    }

    private fun doGenerate(alias: String, strongBox: Boolean): SecretKey {
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, PROVIDER)
        val builder = KeyGenParameterSpec.Builder(
            alias,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(KEY_SIZE)
            .setUserAuthenticationRequired(false)
        if (strongBox) builder.setIsStrongBoxBacked(true)
        generator.init(builder.build())
        return generator.generateKey()
    }

    @Synchronized
    fun delete(alias: String) {
        val keyStore = KeyStore.getInstance(PROVIDER).apply { load(null) }
        if (keyStore.containsAlias(alias)) keyStore.deleteEntry(alias)
    }
}
