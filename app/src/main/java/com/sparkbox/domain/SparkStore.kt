package com.sparkbox.domain

import android.content.Context
import com.sparkbox.data.Account
import com.sparkbox.data.Binding
import com.sparkbox.data.Friend
import com.sparkbox.data.SendLog
import com.sparkbox.data.SparkDatabase

/**
 * 发送引擎需要的持久化能力。用接口而不是直接依赖 Room DAO，
 * 让 SparkService 的编排逻辑可以在纯 JVM 单测里运行。
 */
interface SparkStore {
    suspend fun accounts(): List<Account>
    suspend fun activeBinding(): Binding?

    /** 全部单方面好友目标（含已禁用的），发送时再按 enabled 过滤。 */
    suspend fun friends(): List<Friend>

    suspend fun logsForDay(day: String): List<SendLog>
    suspend fun insertLog(log: SendLog): Long
    suspend fun setting(key: String): String?
    suspend fun saveAccountLogin(
        accountId: Long,
        slot: Int,
        cookieCipher: ByteArray,
        storageCipher: ByteArray?,
        at: Long
    )
    suspend fun markAccountChecked(accountId: Long, checkedAt: Long, status: Int)
}

/** Room 实现，只在 app 运行时使用。 */
class AndroidSparkStore(context: Context) : SparkStore {
    private val db = SparkDatabase.getInstance(context.applicationContext)

    override suspend fun accounts(): List<Account> = db.accountDao().all()

    override suspend fun activeBinding(): Binding? = db.bindingDao().active()

    override suspend fun friends(): List<Friend> = db.friendDao().all()

    override suspend fun logsForDay(day: String): List<SendLog> = db.sendLogDao().byDay(day)

    override suspend fun insertLog(log: SendLog): Long = db.sendLogDao().insert(log)

    override suspend fun setting(key: String): String? = db.settingDao().get(key)

    override suspend fun saveAccountLogin(
        accountId: Long,
        slot: Int,
        cookieCipher: ByteArray,
        storageCipher: ByteArray?,
        at: Long
    ) {
        val current = db.accountDao().bySlot(slot) ?: return
        db.accountDao().update(
            current.copy(
                cookieCipher = cookieCipher,
                storageCipher = storageCipher ?: current.storageCipher,
                lastLoginAt = at
            )
        )
    }

    override suspend fun markAccountChecked(accountId: Long, checkedAt: Long, status: Int) {
        db.accountDao().updateStatus(accountId, checkedAt, status)
    }
}
