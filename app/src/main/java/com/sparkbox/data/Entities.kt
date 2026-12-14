package com.sparkbox.data

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * 账号槽位：v1 只有 0 和 1 两个槽，slot 唯一。
 * cookieCipher / storageCipher 都是 AES-256-GCM 密文，任何日志与 UI 都不得打印明文。
 */
@Entity(tableName = "accounts", indices = [Index(value = ["slot"], unique = true)])
data class Account(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val slot: Int,
    val nickname: String,
    val avatarUrl: String = "",
    val cookieCipher: ByteArray,
    val storageCipher: ByteArray? = null,
    val lastLoginAt: Long = 0,
    val lastCheckedAt: Long = 0,
    val status: Int = 0
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is Account) return false
        return id == other.id && slot == other.slot && nickname == other.nickname &&
            avatarUrl == other.avatarUrl && cookieCipher.contentEquals(other.cookieCipher) &&
            (storageCipher == null && other.storageCipher == null ||
                storageCipher != null && other.storageCipher != null && storageCipher.contentEquals(other.storageCipher)) &&
            lastLoginAt == other.lastLoginAt && lastCheckedAt == other.lastCheckedAt && status == other.status
    }

    override fun hashCode(): Int {
        var result = id.hashCode()
        result = 31 * result + slot
        result = 31 * result + nickname.hashCode()
        result = 31 * result + avatarUrl.hashCode()
        result = 31 * result + cookieCipher.contentHashCode()
        result = 31 * result + (storageCipher?.contentHashCode() ?: 0)
        result = 31 * result + lastLoginAt.hashCode()
        result = 31 * result + lastCheckedAt.hashCode()
        result = 31 * result + status
        return result
    }
}

/** 双向绑定：A 的会话 conversationIdA 指向 B，B 的会话 conversationIdB 指向 A。 */
@Entity(tableName = "bindings")
data class Binding(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val accountAId: Long,
    val accountBId: Long,
    val conversationIdA: String,
    val conversationIdB: String,
    val targetNameA: String,
    val targetNameB: String,
    val enabled: Boolean = true,
    val createdAt: Long = 0
)

/** 每次发送的台账。direction 取 A2B / B2A；status 取 SUCCESS/PENDING/FAILED/NEED_LOGIN/LIMIT/SKIPPED。 */
@Entity(tableName = "send_logs", indices = [Index("day"), Index("accountId"), Index("createdAt")])
data class SendLog(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val day: String,
    val accountId: Long,
    val direction: String,
    val targetName: String,
    val message: String,
    val status: String,
    val evidence: String = "",
    val durationMs: Long = 0,
    val createdAt: Long = 0
)

/** 键值设置表。 */
@Entity(tableName = "settings")
data class Setting(
    @PrimaryKey val key: String,
    val value: String
)

/**
 * 单方面续火花的目标好友：某个账号要每天给哪位好友发一条。
 *
 * 与 [Binding] 的区别：Binding 固定 A↔B 双向一条，Friend 是「某账号 → 某好友」，
 * 因此天然支持单方面（只配 A 的好友、不配 B 的）与多好友（一个账号配多位）。
 * enabled=false 表示暂时跳过这位好友，不动其它配置。
 */
@Entity(
    tableName = "friends",
    indices = [Index(value = ["accountId", "conversationId"], unique = true)]
)
data class Friend(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val accountId: Long,
    val conversationId: String,
    val name: String,
    val avatarUrl: String = "",
    val enabled: Boolean = true,
    val createdAt: Long = 0
)
