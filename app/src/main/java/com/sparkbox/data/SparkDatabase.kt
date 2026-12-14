package com.sparkbox.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverter
import androidx.room.TypeConverters
import java.util.Base64

/** ByteArray 与 Base64 字符串互转，保证 ByteArray 字段在数据库里是可读的 TEXT。 */
class Converters {
    @TypeConverter
    fun fromBytes(value: ByteArray?): String? =
        value?.let { Base64.getEncoder().encodeToString(it) }

    @TypeConverter
    fun toBytes(value: String?): ByteArray? =
        value?.let { Base64.getDecoder().decode(it) }
}

@Database(
    entities = [Account::class, Binding::class, SendLog::class, Setting::class, Friend::class],
    version = 2,
    exportSchema = true
)
@TypeConverters(Converters::class)
abstract class SparkDatabase : RoomDatabase() {
    abstract fun accountDao(): AccountDao
    abstract fun bindingDao(): BindingDao
    abstract fun sendLogDao(): SendLogDao
    abstract fun settingDao(): SettingDao
    abstract fun friendDao(): FriendDao

    companion object {
        @Volatile
        private var instance: SparkDatabase? = null

        fun getInstance(context: Context): SparkDatabase =
            instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    SparkDatabase::class.java,
                    "sparkbox.db"
                )
                    .addMigrations(MIGRATION_1_TO_2)
                    .build()
                    .also { instance = it }
            }

        /**
         * v1 → v2：新增 friends 表，并把现有双向 Binding 拆成两条单方向好友：
         * A 的好友指向 B、B 的好友指向 A，保留原会话 id 与昵称，确保老用户配置不丢。
         */
        private val MIGRATION_1_TO_2 = object : androidx.room.migration.Migration(1, 2) {
            override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS 'friends' (
                        'id' INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        'accountId' INTEGER NOT NULL,
                        'conversationId' TEXT NOT NULL,
                        'name' TEXT NOT NULL,
                        'avatarUrl' TEXT NOT NULL,
                        'enabled' INTEGER NOT NULL,
                        'createdAt' INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE UNIQUE INDEX IF NOT EXISTS index_friends_accountId_conversationId" +
                        " ON 'friends' ('accountId', 'conversationId')"
                )
                db.execSQL(
                    """
                    INSERT INTO friends (accountId, conversationId, name, avatarUrl, enabled, createdAt)
                    SELECT accountAId, conversationIdA, targetNameA, '', 1, createdAt
                    FROM bindings WHERE enabled = 1
                    UNION ALL
                    SELECT accountBId, conversationIdB, targetNameB, '', 1, createdAt
                    FROM bindings WHERE enabled = 1
                    """.trimIndent()
                )
            }
        }
    }
}
