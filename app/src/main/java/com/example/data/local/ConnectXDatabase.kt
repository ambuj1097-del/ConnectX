package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverter
import androidx.room.TypeConverters

class ConnectXTypeConverters {
    @TypeConverter
    fun fromMessageType(value: MessageType): String = value.name

    @TypeConverter
    fun toMessageType(value: String): MessageType =
        enumValues<MessageType>().firstOrNull { it.name == value } ?: MessageType.TEXT

    @TypeConverter
    fun fromMessageStatus(value: MessageStatus): String = value.name

    @TypeConverter
    fun toMessageStatus(value: String): MessageStatus =
        enumValues<MessageStatus>().firstOrNull { it.name == value } ?: MessageStatus.SENT

    @TypeConverter
    fun fromCallDirection(value: CallDirection): String = value.name

    @TypeConverter
    fun toCallDirection(value: String): CallDirection =
        enumValues<CallDirection>().firstOrNull { it.name == value } ?: CallDirection.OUTGOING

    @TypeConverter
    fun fromAlarmCategory(value: AlarmCategory): String = value.name

    @TypeConverter
    fun toAlarmCategory(value: String): AlarmCategory =
        enumValues<AlarmCategory>().firstOrNull { it.name == value } ?: AlarmCategory.GENERAL
}

@Database(
    entities = [
        ContactEntity::class,
        ChatEntity::class,
        MessageEntity::class,
        CallLogEntity::class,
        SmartAlarmEntity::class
    ],
    version = 1,
    exportSchema = false
)
@TypeConverters(ConnectXTypeConverters::class)
abstract class ConnectXDatabase : RoomDatabase() {
    abstract fun contactDao(): ContactDao
    abstract fun chatDao(): ChatDao
    abstract fun messageDao(): MessageDao
    abstract fun callLogDao(): CallLogDao
    abstract fun smartAlarmDao(): SmartAlarmDao

    companion object {
        @Volatile
        private var INSTANCE: ConnectXDatabase? = null

        fun getInstance(context: Context): ConnectXDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    ConnectXDatabase::class.java,
                    "connectx_database"
                ).build().also { INSTANCE = it }
            }
        }
    }
}
