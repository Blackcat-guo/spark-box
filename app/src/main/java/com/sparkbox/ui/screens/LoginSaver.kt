package com.sparkbox.ui.screens

import android.content.Context
import com.sparkbox.data.Account
import com.sparkbox.data.SparkDatabase
import com.sparkbox.domain.SparkService
import com.sparkbox.security.AccountCipher
import com.sparkbox.security.KeystoreKeys
import com.sparkbox.webview.CookieCodec
import com.sparkbox.webview.LoginFlow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/**
 * 登录成功后的落库逻辑，扫码 / 账号 / Cookie 三种方式共用：
 * 抓 Cookie 头与 localStorage，AES-256-GCM 加密后写入 Account(status=OK)。
 */
object LoginSaver {

    suspend fun save(
        context: Context,
        slot: Int,
        cookies: List<Pair<String, String>>,
        profile: LoginFlow.Profile,
        storage: Map<String, String>
    ): Account {
        val label = if (slot == 0) "A" else "B"
        return withContext(Dispatchers.Default) {
            val cipher = AccountCipher(
                keySupplier = {
                    KeystoreKeys.secretKey(SparkService.KEY_ALIAS, allowSlowWork = true)
                },
                persistent = true
            )
            val storageCipher = if (storage.isEmpty()) {
                null
            } else {
                cipher.encryptCookie(Json.encodeToString(storage), slot)
            }
            val now = System.currentTimeMillis()
            val account = Account(
                slot = slot,
                nickname = profile.nickname.ifBlank { "账号 " + label },
                avatarUrl = profile.avatarUrl,
                cookieCipher = cipher.encryptCookie(CookieCodec.toCookieHeader(cookies), slot),
                storageCipher = storageCipher,
                lastLoginAt = now,
                lastCheckedAt = now,
                status = SparkService.ACCOUNT_STATUS_OK
            )
            SparkDatabase.getInstance(context).accountDao().upsert(account)
            account
        }
    }
}
