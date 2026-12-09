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
    entities = [Account::class, Binding::class, SendLog::class, Setting::class],
    version = 1,
    exportSchema = true
)
@TypeConverters(Converters::class)
abstract class SparkDatabase : RoomDatabase() {
    abstract fun accountDao(): AccountDao
    abstract fun bindingDao(): BindingDao
    abstract fun sendLogDao(): SendLogDao
    abstract fun settingDao(): SettingDao

    companion object {
        @Volatile
        private var instance: SparkDatabase? = null

        fun getInstance(context: Context): SparkDatabase =
            instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    SparkDatabase::class.java,
                    "sparkbox.db"
                ).build().also { instance = it }
            }
    }
}
