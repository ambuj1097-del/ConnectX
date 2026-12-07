package com.example.data.repository

import com.example.data.local.AlarmCategory
import com.example.data.local.CallDirection
import com.example.data.local.CallLogDao
import com.example.data.local.CallLogEntity
import com.example.data.local.ChatDao
import com.example.data.local.ChatEntity
import com.example.data.local.ContactDao
import com.example.data.local.ContactEntity
import com.example.data.local.MessageDao
import com.example.data.local.MessageEntity
import com.example.data.local.MessageStatus
import com.example.data.local.MessageType
import com.example.data.local.SmartAlarmDao
import com.example.data.local.SmartAlarmEntity
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow

class ConnectXRepository(
    private val contactDao: ContactDao,
    private val chatDao: ChatDao,
    private val messageDao: MessageDao,
    private val callLogDao: CallLogDao,
    private val alarmDao: SmartAlarmDao
) {
    val contacts: Flow<List<ContactEntity>> = contactDao.observeAllContacts()
    val chats: Flow<List<ChatEntity>> = chatDao.observeAllChats()
    val callLogs: Flow<List<CallLogEntity>> = callLogDao.observeAllCalls()
    val alarms: Flow<List<SmartAlarmEntity>> = alarmDao.observeAllAlarms()
    val enabledAlarms: Flow<List<SmartAlarmEntity>> = alarmDao.observeEnabledAlarms()

    fun observeChat(chatId: Long): Flow<ChatEntity?> = chatDao.observeChat(chatId)
    fun observeMessages(chatId: Long): Flow<List<MessageEntity>> = messageDao.observeMessagesForChat(chatId)

    suspend fun addContact(name: String, phone: String, about: String): Long {
        val colors = listOf(0xFF10B981L, 0xFF0EA5E9L, 0xFF8B5CF6L, 0xFFF59E0BL, 0xFFEC4899L, 0xFF14B8A6L)
        val color = colors[(name.hashCode() and 0x7fffffff) % colors.size]
        return contactDao.insertContact(
            ContactEntity(
                name = name.trim(),
                phone = phone.trim(),
                about = about.trim().ifEmpty { "Available on ConnectX" },
                avatarColorHex = color,
                online = true,
                lastSeenMillis = System.currentTimeMillis()
            )
        )
    }

    suspend fun deleteContact(contact: ContactEntity) = contactDao.deleteContact(contact)

    suspend fun getOrCreateDirectChat(contact: ContactEntity): Long {
        val existing = chatDao.getDirectChatForContact(contact.id)
        if (existing != null) return existing.id
        return chatDao.insertChat(
            ChatEntity(
                title = contact.name,
                isGroup = false,
                contactId = contact.id,
                participantNamesCsv = contact.name,
                lastMessagePreview = "Tap to start messaging",
                lastMessageTimeMillis = System.currentTimeMillis(),
                avatarColorHex = contact.avatarColorHex,
                online = contact.online,
                lastSeenMillis = contact.lastSeenMillis
            )
        )
    }

    suspend fun createGroupChat(title: String, members: List<ContactEntity>): Long {
        val names = members.joinToString(", ") { it.name }
        val chatId = chatDao.insertChat(
            ChatEntity(
                title = title.trim(),
                isGroup = true,
                contactId = null,
                participantNamesCsv = names,
                lastMessagePreview = "Group created with ${members.size} members",
                lastMessageTimeMillis = System.currentTimeMillis(),
                avatarColorHex = 0xFF059669L,
                online = true
            )
        )
        messageDao.insertMessage(
            MessageEntity(
                chatId = chatId,
                senderName = "System",
                isFromMe = false,
                type = MessageType.TEXT,
                textContent = "Group \"$title\" created with $names",
                status = MessageStatus.READ,
                timestampMillis = System.currentTimeMillis()
            )
        )
        return chatId
    }

    suspend fun togglePinChat(chat: ChatEntity) {
        chatDao.updateChat(chat.copy(pinned = !chat.pinned))
    }

    suspend fun clearChatUnread(chatId: Long) {
        chatDao.clearUnread(chatId)
    }

    suspend fun deleteChat(chatId: Long) {
        messageDao.deleteMessagesForChat(chatId)
        chatDao.deleteChatById(chatId)
    }

    suspend fun sendMessage(
        chatId: Long,
        senderName: String,
        type: MessageType,
        textContent: String = "",
        mediaUri: String? = null,
        fileName: String? = null,
        fileSizeBytes: Long = 0L,
        voiceDurationSec: Int = 0
    ): Long {
        val now = System.currentTimeMillis()
        val msgId = messageDao.insertMessage(
            MessageEntity(
                chatId = chatId,
                senderName = senderName,
                isFromMe = true,
                type = type,
                textContent = textContent,
                mediaUri = mediaUri,
                fileName = fileName,
                fileSizeBytes = fileSizeBytes,
                voiceDurationSec = voiceDurationSec,
                status = MessageStatus.SENT,
                timestampMillis = now
            )
        )
        val preview = when (type) {
            MessageType.TEXT -> textContent
            MessageType.IMAGE -> "Photo"
            MessageType.VIDEO -> "Video"
            MessageType.DOCUMENT -> "Document: ${fileName ?: "File"}"
            MessageType.VOICE -> "Voice message (${voiceDurationSec}s)"
        }
        chatDao.getChatById(chatId)?.let { chat ->
            chatDao.updateChat(
                chat.copy(
                    lastMessagePreview = preview,
                    lastMessageTimeMillis = now
                )
            )
        }
        return msgId
    }

    suspend fun progressLocalDeliveryReceipts(messageId: Long) {
        delay(450)
        messageDao.updateMessageStatus(messageId, MessageStatus.DELIVERED)
        delay(650)
        messageDao.updateMessageStatus(messageId, MessageStatus.READ)
    }

    suspend fun receiveLocalReply(chatId: Long, senderName: String, replyText: String) {
        val now = System.currentTimeMillis()
        messageDao.insertMessage(
            MessageEntity(
                chatId = chatId,
                senderName = senderName,
                isFromMe = false,
                type = MessageType.TEXT,
                textContent = replyText,
                status = MessageStatus.READ,
                timestampMillis = now
            )
        )
        chatDao.getChatById(chatId)?.let { chat ->
            chatDao.updateChat(
                chat.copy(
                    lastMessagePreview = replyText,
                    lastMessageTimeMillis = now
                )
            )
        }
    }

    suspend fun logCall(
        contactId: Long?,
        contactName: String,
        contactPhone: String,
        isVideo: Boolean,
        direction: CallDirection,
        durationSec: Int
    ): Long {
        return callLogDao.insertCall(
            CallLogEntity(
                contactId = contactId,
                contactName = contactName,
                contactPhone = contactPhone,
                isVideo = isVideo,
                direction = direction,
                durationSec = durationSec,
                timestampMillis = System.currentTimeMillis()
            )
        )
    }

    suspend fun clearCallHistory() = callLogDao.clearCallHistory()

    suspend fun saveAlarm(alarm: SmartAlarmEntity): Long = alarmDao.insertAlarm(alarm)

    suspend fun updateAlarm(alarm: SmartAlarmEntity) = alarmDao.updateAlarm(alarm)

    suspend fun deleteAlarm(id: Long) = alarmDao.deleteAlarmById(id)

    suspend fun getAlarmById(id: Long): SmartAlarmEntity? = alarmDao.getAlarmById(id)

    suspend fun getEnabledAlarmsOnce(): List<SmartAlarmEntity> = alarmDao.getEnabledAlarmsOnce()

    suspend fun populateStarterContactsIfEmpty() {
        val aaravId = addContact("Aarav Sharma", "+1 (415) 555-0142", "Product Designer • ConnectX")
        val mayaId = addContact("Maya Lin", "+1 (415) 555-0198", "Morning runner & coffee lover")
        val devId = addContact("Devon Brooks", "+1 (415) 555-0174", "Engineering Lead")

        val now = System.currentTimeMillis()
        val c1 = chatDao.insertChat(
            ChatEntity(
                title = "Aarav Sharma",
                isGroup = false,
                contactId = aaravId,
                participantNamesCsv = "Aarav Sharma",
                lastMessagePreview = "Tap to message or start an HD call",
                lastMessageTimeMillis = now - 120_000,
                avatarColorHex = 0xFF10B981L,
                online = true
            )
        )
        messageDao.insertMessage(
            MessageEntity(
                chatId = c1,
                senderName = "Aarav Sharma",
                isFromMe = false,
                type = MessageType.TEXT,
                textContent = "Welcome to ConnectX! Send text, media, voice notes, or schedule a call reminder.",
                status = MessageStatus.READ,
                timestampMillis = now - 120_000
            )
        )

        val maya = contactDao.getContactById(mayaId)
        val dev = contactDao.getContactById(devId)
        if (maya != null && dev != null) {
            createGroupChat("Weekend Sync", listOf(maya, dev))
        }

        alarmDao.insertAlarm(
            SmartAlarmEntity(
                title = "Call Aarav for Standup",
                hour = 9,
                minute = 0,
                repeatDaysMask = 0b0011111, // Mon-Fri
                enabled = false,
                soundTitle = "Default Alarm",
                category = AlarmCategory.CALL_FRIEND,
                linkedContactId = aaravId,
                linkedContactName = "Aarav Sharma",
                linkedContactPhone = "+1 (415) 555-0142",
                taskNote = "Quick voice sync before sprint review",
                snoozeMinutes = 5
            )
        )
    }
}
