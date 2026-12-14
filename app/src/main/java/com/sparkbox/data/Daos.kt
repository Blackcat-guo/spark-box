package com.sparkbox.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface AccountDao {
    @Query("SELECT * FROM accounts ORDER BY slot ASC")
    fun observeAll(): Flow<List<Account>>

    @Query("SELECT * FROM accounts ORDER BY slot ASC")
    suspend fun all(): List<Account>

    @Query("SELECT * FROM accounts WHERE slot = :slot LIMIT 1")
    suspend fun bySlot(slot: Int): Account?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(account: Account): Long

    @Update
    suspend fun update(account: Account)

    @Query("UPDATE accounts SET lastCheckedAt = :checkedAt, status = :status WHERE id = :id")
    suspend fun updateStatus(id: Long, checkedAt: Long, status: Int)

    @Query("DELETE FROM accounts WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("DELETE FROM accounts")
    suspend fun clear()
}

@Dao
interface BindingDao {
    @Query("SELECT * FROM bindings WHERE enabled = 1 ORDER BY id DESC LIMIT 1")
    fun observeActive(): Flow<Binding?>

    @Query("SELECT * FROM bindings WHERE enabled = 1 ORDER BY id DESC LIMIT 1")
    suspend fun active(): Binding?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(binding: Binding): Long

    @Query("UPDATE bindings SET enabled = :enabled WHERE id = :id")
    suspend fun setEnabled(id: Long, enabled: Boolean)

    @Query("DELETE FROM bindings")
    suspend fun clear()
}

@Dao
interface SendLogDao {
    @Query("SELECT * FROM send_logs ORDER BY createdAt DESC LIMIT :limit")
    fun observeRecent(limit: Int = 200): Flow<List<SendLog>>

    @Query("SELECT * FROM send_logs ORDER BY createdAt DESC LIMIT :limit")
    suspend fun recent(limit: Int = 200): List<SendLog>

    @Query("SELECT * FROM send_logs WHERE day = :day ORDER BY createdAt DESC")
    suspend fun byDay(day: String): List<SendLog>

    @Query("SELECT * FROM send_logs WHERE day = :day AND accountId = :accountId AND direction = :direction ORDER BY createdAt DESC LIMIT 1")
    suspend fun find(day: String, accountId: Long, direction: String): SendLog?

    @Insert
    suspend fun insert(log: SendLog): Long

    @Query("DELETE FROM send_logs WHERE day < :beforeDay")
    suspend fun deleteBefore(beforeDay: String)

    @Query("DELETE FROM send_logs")
    suspend fun clear()
}

/** 单方面续火花的好友列表。accountId + conversationId 唯一，一个账号可配多名好友。 */
@Dao
interface FriendDao {
    @Query("SELECT * FROM friends ORDER BY accountId ASC, id ASC")
    fun observeAll(): Flow<List<Friend>>

    @Query("SELECT * FROM friends ORDER BY accountId ASC, id ASC")
    suspend fun all(): List<Friend>

    @Query("SELECT * FROM friends WHERE accountId = :accountId ORDER BY id ASC")
    suspend fun byAccount(accountId: Long): List<Friend>

    @Query("SELECT * FROM friends WHERE id = :id LIMIT 1")
    suspend fun byId(id: Long): Friend?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(friend: Friend): Long

    @Query("UPDATE friends SET enabled = :enabled WHERE id = :id")
    suspend fun setEnabled(id: Long, enabled: Boolean)

    @Query("DELETE FROM friends WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("DELETE FROM friends WHERE accountId = :accountId")
    suspend fun clearAccount(accountId: Long)

    @Query("DELETE FROM friends")
    suspend fun clear()
}

@Dao
interface SettingDao {
    @Query("SELECT * FROM settings ORDER BY key ASC")
    fun observeAll(): Flow<List<Setting>>

    @Query("SELECT value FROM settings WHERE key = :key LIMIT 1")
    suspend fun get(key: String): String?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun put(setting: Setting)

    suspend fun put(key: String, value: String) = put(Setting(key, value))

    @Query("DELETE FROM settings WHERE key = :key")
    suspend fun remove(key: String)
}
