package com.example.data.local

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface ContactDao {
    @Query("SELECT * FROM contacts ORDER BY name ASC")
    fun observeAllContacts(): Flow<List<ContactEntity>>

    @Query("SELECT * FROM contacts WHERE id = :id LIMIT 1")
    suspend fun getContactById(id: Long): ContactEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertContact(contact: ContactEntity): Long

    @Update
    suspend fun updateContact(contact: ContactEntity)

    @Delete
    suspend fun deleteContact(contact: ContactEntity)
}

@Dao
interface ChatDao {
    @Query("SELECT * FROM chats ORDER BY pinned DESC, lastMessageTimeMillis DESC")
    fun observeAllChats(): Flow<List<ChatEntity>>

    @Query("SELECT * FROM chats WHERE id = :chatId LIMIT 1")
    fun observeChat(chatId: Long): Flow<ChatEntity?>

    @Query("SELECT * FROM chats WHERE id = :chatId LIMIT 1")
    suspend fun getChatById(chatId: Long): ChatEntity?

    @Query("SELECT * FROM chats WHERE isGroup = 0 AND contactId = :contactId LIMIT 1")
    suspend fun getDirectChatForContact(contactId: Long): ChatEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertChat(chat: ChatEntity): Long

    @Update
    suspend fun updateChat(chat: ChatEntity)

    @Query("UPDATE chats SET unreadCount = 0 WHERE id = :chatId")
    suspend fun clearUnread(chatId: Long)

    @Query("DELETE FROM chats WHERE id = :chatId")
    suspend fun deleteChatById(chatId: Long)
}

@Dao
interface MessageDao {
    @Query("SELECT * FROM messages WHERE chatId = :chatId ORDER BY timestampMillis ASC")
    fun observeMessagesForChat(chatId: Long): Flow<List<MessageEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMessage(message: MessageEntity): Long

    @Query("UPDATE messages SET status = :status WHERE id = :messageId")
    suspend fun updateMessageStatus(messageId: Long, status: MessageStatus)

    @Query("UPDATE messages SET status = 'READ' WHERE chatId = :chatId AND isFromMe = 1")
    suspend fun markOutgoingMessagesRead(chatId: Long)

    @Query("DELETE FROM messages WHERE chatId = :chatId")
    suspend fun deleteMessagesForChat(chatId: Long)
}

@Dao
interface CallLogDao {
    @Query("SELECT * FROM call_logs ORDER BY timestampMillis DESC")
    fun observeAllCalls(): Flow<List<CallLogEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCall(call: CallLogEntity): Long

    @Query("DELETE FROM call_logs")
    suspend fun clearCallHistory()
}

@Dao
interface SmartAlarmDao {
    @Query("SELECT * FROM smart_alarms ORDER BY hour ASC, minute ASC")
    fun observeAllAlarms(): Flow<List<SmartAlarmEntity>>

    @Query("SELECT * FROM smart_alarms WHERE enabled = 1 ORDER BY nextTriggerMillis ASC")
    fun observeEnabledAlarms(): Flow<List<SmartAlarmEntity>>

    @Query("SELECT * FROM smart_alarms WHERE enabled = 1")
    suspend fun getEnabledAlarmsOnce(): List<SmartAlarmEntity>

    @Query("SELECT * FROM smart_alarms WHERE id = :id LIMIT 1")
    suspend fun getAlarmById(id: Long): SmartAlarmEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAlarm(alarm: SmartAlarmEntity): Long

    @Update
    suspend fun updateAlarm(alarm: SmartAlarmEntity)

    @Query("DELETE FROM smart_alarms WHERE id = :id")
    suspend fun deleteAlarmById(id: Long)
}
