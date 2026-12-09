package com.sparkbox.backup

import android.content.Context
import androidx.annotation.Keep
import com.sparkbox.data.Account
import com.sparkbox.data.Binding
import com.sparkbox.data.SparkDatabase
import com.sparkbox.domain.SparkService
import com.sparkbox.security.AccountCipher
import com.sparkbox.security.KeystoreKeys
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Keep
@Serializable
data class BackupAccount(
    val slot: Int,
    val nickname: String,
    val avatarUrl: String = "",
    val cookie: String,
    val storage: String? = null,
    val lastLoginAt: Long = 0,
    val lastCheckedAt: Long = 0,
    val status: Int = 0
)

@Keep
@Serializable
data class BackupBinding(
    val accountASlot: Int,
    val accountBSlot: Int,
    val conversationIdA: String,
    val conversationIdB: String,
    val targetNameA: String,
    val targetNameB: String
)

@Keep
@Serializable
data class BackupPayload(
    val version: Int = 1,
    val accounts: List<BackupAccount> = emptyList(),
    val binding: BackupBinding? = null
)

data class ImportResult(
    val accountsRestored: Int,
    val bindingsRestored: Int,
    val skipped: Int
)

/**
 * .spark 备份的导出/导入。备份内是口令加密的明文 Cookie（跨设备可恢复），
 * 导入时再用本机 Keystore 重新加密后落库。
 */
object BackupManager {

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private fun newCipher(): AccountCipher = AccountCipher(
        keySupplier = { KeystoreKeys.secretKey(SparkService.KEY_ALIAS, allowSlowWork = true) },
        persistent = true
    )

    suspend fun export(context: Context, password: CharArray): ByteArray = withContext(Dispatchers.IO) {
        val db = SparkDatabase.getInstance(context.applicationContext)
        val cipher = newCipher()
        val accounts = db.accountDao().all().mapNotNull { account ->
            try {
                val cookie = cipher.decryptCookie(account.cookieCipher, account.slot)
                val storage = account.storageCipher?.let { cipher.decryptCookie(it, account.slot) }
                BackupAccount(
                    slot = account.slot,
                    nickname = account.nickname,
                    avatarUrl = account.avatarUrl,
                    cookie = cookie,
                    storage = storage,
                    lastLoginAt = account.lastLoginAt,
                    lastCheckedAt = account.lastCheckedAt,
                    status = account.status
                )
            } catch (e: Exception) {
                null
            }
        }
        val binding = db.bindingDao().active()?.let { item ->
            BackupBinding(
                accountASlot = 0,
                accountBSlot = 1,
                conversationIdA = item.conversationIdA,
                conversationIdB = item.conversationIdB,
                targetNameA = item.targetNameA,
                targetNameB = item.targetNameB
            )
        }
        val payload = BackupPayload(accounts = accounts, binding = binding)
        val plain = json.encodeToString(payload).toByteArray(Charsets.UTF_8)
        BackupCodec.encode(plain, password)
    }

    suspend fun import(context: Context, blob: ByteArray, password: CharArray): ImportResult =
        withContext(Dispatchers.IO) {
            val plain = BackupCodec.decode(blob, password)
            val payload = json.decodeFromString<BackupPayload>(String(plain, Charsets.UTF_8))
            val db = SparkDatabase.getInstance(context.applicationContext)
            val cipher = newCipher()
            var skipped = 0
            var accountsRestored = 0
            var bindingsRestored = 0

            for (source in payload.accounts) {
                try {
                    db.accountDao().upsert(
                        Account(
                            slot = source.slot,
                            nickname = source.nickname,
                            avatarUrl = source.avatarUrl,
                            cookieCipher = cipher.encryptCookie(source.cookie, source.slot),
                            storageCipher = source.storage?.let {
                                cipher.encryptCookie(it, source.slot)
                            },
                            lastLoginAt = source.lastLoginAt,
                            lastCheckedAt = source.lastCheckedAt,
                            status = source.status
                        )
                    )
                    accountsRestored++
                } catch (e: Exception) {
                    skipped++
                }
            }

            val target = payload.binding
            if (target != null) {
                val accountA = db.accountDao().bySlot(target.accountASlot)
                val accountB = db.accountDao().bySlot(target.accountBSlot)
                if (accountA != null && accountB != null) {
                    db.bindingDao().clear()
                    db.bindingDao().upsert(
                        Binding(
                            accountAId = accountA.id,
                            accountBId = accountB.id,
                            conversationIdA = target.conversationIdA,
                            conversationIdB = target.conversationIdB,
                            targetNameA = target.targetNameA,
                            targetNameB = target.targetNameB,
                            enabled = true,
                            createdAt = System.currentTimeMillis()
                        )
                    )
                    bindingsRestored = 1
                } else {
                    skipped++
                }
            }
            ImportResult(accountsRestored, bindingsRestored, skipped)
        }
}
