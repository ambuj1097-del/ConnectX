package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

enum class MessageType {
    TEXT, IMAGE, VIDEO, DOCUMENT, VOICE
}

enum class MessageStatus {
    SENT, DELIVERED, READ
}

enum class CallDirection {
    OUTGOING, INCOMING, MISSED
}

enum class AlarmCategory(val label: String) {
    GENERAL("Alarm"),
    CALL_FRIEND("Call Friend"),
    MESSAGE_FRIEND("Message Friend"),
    TASK("Personal Task")
}

enum class ThemeMode(val label: String) {
    SYSTEM("System"),
    DARK("Dark Navy"),
    LIGHT("Light Mint")
}

@Entity(tableName = "contacts")
data class ContactEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val name: String,
    val phone: String,
    val about: String = "Available on ConnectX",
    val avatarColorHex: Long = 0xFF10B981,
    val avatarUri: String? = null,
    val online: Boolean = true,
    val lastSeenMillis: Long = System.currentTimeMillis()
)

@Entity(tableName = "chats")
data class ChatEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val title: String,
    val isGroup: Boolean = false,
    val contactId: Long? = null,
    val participantNamesCsv: String = "",
    val lastMessagePreview: String = "",
    val lastMessageTimeMillis: Long = System.currentTimeMillis(),
    val unreadCount: Int = 0,
    val pinned: Boolean = false,
    val avatarColorHex: Long = 0xFF10B981,
    val online: Boolean = true,
    val lastSeenMillis: Long = System.currentTimeMillis()
)

@Entity(tableName = "messages")
data class MessageEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val chatId: Long,
    val senderName: String,
    val isFromMe: Boolean,
    val type: MessageType = MessageType.TEXT,
    val textContent: String = "",
    val mediaUri: String? = null,
    val fileName: String? = null,
    val fileSizeBytes: Long = 0L,
    val voiceDurationSec: Int = 0,
    val status: MessageStatus = MessageStatus.SENT,
    val timestampMillis: Long = System.currentTimeMillis()
)

@Entity(tableName = "call_logs")
data class CallLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val contactId: Long? = null,
    val contactName: String,
    val contactPhone: String,
    val isVideo: Boolean = false,
    val direction: CallDirection = CallDirection.OUTGOING,
    val durationSec: Int = 0,
    val timestampMillis: Long = System.currentTimeMillis()
)

@Entity(tableName = "smart_alarms")
data class SmartAlarmEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val title: String,
    val hour: Int,
    val minute: Int,
    val repeatDaysMask: Int = 0, // bit 0 = Mon .. bit 6 = Sun
    val enabled: Boolean = true,
    val soundUri: String = "",
    val soundTitle: String = "Default Alarm",
    val category: AlarmCategory = AlarmCategory.GENERAL,
    val linkedContactId: Long? = null,
    val linkedContactName: String? = null,
    val linkedContactPhone: String? = null,
    val taskNote: String = "",
    val snoozeMinutes: Int = 5,
    val nextTriggerMillis: Long = 0L
)
