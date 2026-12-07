package com.example.ui.viewmodel

import android.app.Application
import android.content.Context
import android.media.AudioManager
import android.net.Uri
import android.provider.OpenableColumns
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.alarm.AlarmAudioPlayer
import com.example.alarm.AlarmSoundOption
import com.example.alarm.SmartAlarmScheduler
import com.example.data.local.AlarmCategory
import com.example.data.local.CallDirection
import com.example.data.local.CallLogEntity
import com.example.data.local.ChatEntity
import com.example.data.local.ConnectXDatabase
import com.example.data.local.ContactEntity
import com.example.data.local.MessageEntity
import com.example.data.local.MessageType
import com.example.data.local.SmartAlarmEntity
import com.example.data.local.ThemeMode
import com.example.data.local.UserPreferencesRepository
import com.example.data.local.UserProfileState
import com.example.data.repository.ConnectXRepository
import com.example.media.VoicePlaybackState
import com.example.media.VoicePlayerHelper
import com.example.media.VoiceRecorderHelper
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class CallStage {
    IDLE, OUTGOING, INCOMING, CONNECTED
}

data class ActiveCallUiState(
    val stage: CallStage = CallStage.IDLE,
    val contactId: Long? = null,
    val contactName: String = "",
    val contactPhone: String = "",
    val isVideo: Boolean = false,
    val isMuted: Boolean = false,
    val isSpeakerOn: Boolean = false,
    val isCameraOn: Boolean = true,
    val useFrontCamera: Boolean = true,
    val elapsedSec: Int = 0
)

class ConnectXViewModel(application: Application) : AndroidViewModel(application) {

    private val db = ConnectXDatabase.getInstance(application)
    private val repository = ConnectXRepository(
        contactDao = db.contactDao(),
        chatDao = db.chatDao(),
        messageDao = db.messageDao(),
        callLogDao = db.callLogDao(),
        alarmDao = db.smartAlarmDao()
    )
    private val userPrefs = UserPreferencesRepository(application)
    private val voiceRecorder = VoiceRecorderHelper(application)
    private val voicePlayer = VoicePlayerHelper(application, viewModelScope)

    val userProfile: StateFlow<UserProfileState> = userPrefs.userProfile
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), UserProfileState())

    val contacts: StateFlow<List<ContactEntity>> = repository.contacts
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val chats: StateFlow<List<ChatEntity>> = repository.chats
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val callLogs: StateFlow<List<CallLogEntity>> = repository.callLogs
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val alarms: StateFlow<List<SmartAlarmEntity>> = repository.alarms
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val enabledAlarms: StateFlow<List<SmartAlarmEntity>> = repository.enabledAlarms
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val voicePlaybackState: StateFlow<VoicePlaybackState> = voicePlayer.state

    private val _callState = MutableStateFlow(ActiveCallUiState())
    val callState: StateFlow<ActiveCallUiState> = _callState.asStateFlow()

    private val _isRecordingVoice = MutableStateFlow(false)
    val isRecordingVoice: StateFlow<Boolean> = _isRecordingVoice.asStateFlow()

    private val _recordingSeconds = MutableStateFlow(0)
    val recordingSeconds: StateFlow<Int> = _recordingSeconds.asStateFlow()

    private val _uiMessage = MutableSharedFlow<String>()
    val uiMessage: SharedFlow<String> = _uiMessage.asSharedFlow()

    private var callTimerJob: Job? = null
    private var recordingTimerJob: Job? = null

    fun observeChat(chatId: Long): Flow<ChatEntity?> = repository.observeChat(chatId)
    fun observeMessages(chatId: Long): Flow<List<MessageEntity>> = repository.observeMessages(chatId)

    // --- Authentication & Profile ---

    fun completeSignIn(name: String, phone: String, avatarUri: String?) {
        viewModelScope.launch {
            userPrefs.completeSignIn(name, phone, avatarUri)
            _uiMessage.emit("Signed in as $name")
        }
    }

    fun updateProfile(name: String, about: String, avatarUri: String?) {
        viewModelScope.launch {
            userPrefs.updateProfile(name, about, avatarUri)
            _uiMessage.emit("Profile updated")
        }
    }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch {
            userPrefs.setThemeMode(mode)
        }
    }

    fun logout() {
        viewModelScope.launch {
            voicePlayer.stop()
            userPrefs.logout()
        }
    }

    // --- Contacts & Chats ---

    fun addContact(name: String, phone: String, about: String, onCreated: (Long) -> Unit = {}) {
        viewModelScope.launch {
            val id = repository.addContact(name, phone, about)
            _uiMessage.emit("Contact \"$name\" saved")
            onCreated(id)
        }
    }

    fun deleteContact(contact: ContactEntity) {
        viewModelScope.launch {
            repository.deleteContact(contact)
            _uiMessage.emit("Removed ${contact.name}")
        }
    }

    fun openChatWithContact(contact: ContactEntity, onChatReady: (Long) -> Unit) {
        viewModelScope.launch {
            val chatId = repository.getOrCreateDirectChat(contact)
            onChatReady(chatId)
        }
    }

    fun openChatWithContactId(contactId: Long, onChatReady: (Long) -> Unit) {
        viewModelScope.launch {
            val contact = contacts.value.firstOrNull { it.id == contactId } ?: return@launch
            val chatId = repository.getOrCreateDirectChat(contact)
            onChatReady(chatId)
        }
    }

    fun createGroupChat(title: String, members: List<ContactEntity>, onChatReady: (Long) -> Unit) {
        viewModelScope.launch {
            val chatId = repository.createGroupChat(title, members)
            _uiMessage.emit("Group \"$title\" created")
            onChatReady(chatId)
        }
    }

    fun togglePinChat(chat: ChatEntity) {
        viewModelScope.launch {
            repository.togglePinChat(chat)
        }
    }

    fun clearChatUnread(chatId: Long) {
        viewModelScope.launch {
            repository.clearChatUnread(chatId)
        }
    }

    fun deleteChat(chatId: Long) {
        viewModelScope.launch {
            repository.deleteChat(chatId)
            _uiMessage.emit("Conversation deleted")
        }
    }

    fun populateStarterWorkspace() {
        viewModelScope.launch {
            repository.populateStarterContactsIfEmpty()
            _uiMessage.emit("Starter contacts & sample group added")
        }
    }

    // --- Messaging ---

    fun sendTextMessage(chatId: Long, text: String) {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return
        viewModelScope.launch {
            val sender = userProfile.value.displayName.ifBlank { "You" }
            val msgId = repository.sendMessage(
                chatId = chatId,
                senderName = sender,
                type = MessageType.TEXT,
                textContent = trimmed
            )
            repository.progressLocalDeliveryReceipts(msgId)
        }
    }

    fun sendMediaMessage(chatId: Long, uri: Uri, isVideo: Boolean) {
        viewModelScope.launch {
            val sender = userProfile.value.displayName.ifBlank { "You" }
            val (name, size) = queryFileMeta(uri)
            val msgId = repository.sendMessage(
                chatId = chatId,
                senderName = sender,
                type = if (isVideo) MessageType.VIDEO else MessageType.IMAGE,
                textContent = if (isVideo) "Video attachment" else "Photo attachment",
                mediaUri = uri.toString(),
                fileName = name,
                fileSizeBytes = size
            )
            repository.progressLocalDeliveryReceipts(msgId)
        }
    }

    fun sendDocumentMessage(chatId: Long, uri: Uri) {
        viewModelScope.launch {
            val sender = userProfile.value.displayName.ifBlank { "You" }
            val (name, size) = queryFileMeta(uri)
            val msgId = repository.sendMessage(
                chatId = chatId,
                senderName = sender,
                type = MessageType.DOCUMENT,
                textContent = name ?: "Document",
                mediaUri = uri.toString(),
                fileName = name ?: "Document",
                fileSizeBytes = size
            )
            repository.progressLocalDeliveryReceipts(msgId)
        }
    }

    fun startVoiceRecording() {
        if (_isRecordingVoice.value) return
        val started = voiceRecorder.startRecording()
        if (!started) {
            viewModelScope.launch { _uiMessage.emit("Unable to access microphone for voice note") }
            return
        }
        _isRecordingVoice.value = true
        _recordingSeconds.value = 0
        recordingTimerJob?.cancel()
        recordingTimerJob = viewModelScope.launch {
            while (_isRecordingVoice.value) {
                delay(1000)
                _recordingSeconds.value += 1
            }
        }
    }

    fun stopAndSendVoiceRecording(chatId: Long) {
        if (!_isRecordingVoice.value) return
        _isRecordingVoice.value = false
        recordingTimerJob?.cancel()
        val result = voiceRecorder.stopAndSave()
        _recordingSeconds.value = 0
        if (result == null) {
            viewModelScope.launch { _uiMessage.emit("Voice note too short") }
            return
        }
        val (uriString, durationSec) = result
        viewModelScope.launch {
            val sender = userProfile.value.displayName.ifBlank { "You" }
            val msgId = repository.sendMessage(
                chatId = chatId,
                senderName = sender,
                type = MessageType.VOICE,
                textContent = "Voice message",
                mediaUri = uriString,
                voiceDurationSec = durationSec
            )
            repository.progressLocalDeliveryReceipts(msgId)
        }
    }

    fun cancelVoiceRecording() {
        _isRecordingVoice.value = false
        recordingTimerJob?.cancel()
        _recordingSeconds.value = 0
        voiceRecorder.stopAndDiscard()
    }

    fun toggleVoicePlayback(messageId: Long, uriString: String?) {
        if (uriString.isNullOrBlank()) return
        voicePlayer.togglePlay(messageId, uriString)
    }

    private fun queryFileMeta(uri: Uri): Pair<String?, Long> {
        var name: String? = null
        var size = 0L
        try {
            getApplication<Application>().contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                if (cursor.moveToFirst()) {
                    if (nameIdx >= 0) name = cursor.getString(nameIdx)
                    if (sizeIdx >= 0) size = cursor.getLong(sizeIdx)
                }
            }
        } catch (_: Exception) {
        }
        return name to size
    }

    // --- Voice & Video Calling ---

    fun startOutgoingCall(contactId: Long?, contactName: String, contactPhone: String, isVideo: Boolean) {
        callTimerJob?.cancel()
        _callState.value = ActiveCallUiState(
            stage = CallStage.OUTGOING,
            contactId = contactId,
            contactName = contactName,
            contactPhone = contactPhone,
            isVideo = isVideo,
            isSpeakerOn = isVideo,
            isCameraOn = isVideo,
            useFrontCamera = true,
            elapsedSec = 0
        )
        applyAudioRouting(muted = false, speaker = isVideo)

        callTimerJob = viewModelScope.launch {
            delay(2200)
            if (_callState.value.stage == CallStage.OUTGOING) {
                _callState.value = _callState.value.copy(stage = CallStage.CONNECTED, elapsedSec = 0)
                while (_callState.value.stage == CallStage.CONNECTED) {
                    delay(1000)
                    _callState.value = _callState.value.copy(elapsedSec = _callState.value.elapsedSec + 1)
                }
            }
        }
    }

    fun triggerIncomingCallTest(contact: ContactEntity, isVideo: Boolean) {
        callTimerJob?.cancel()
        _callState.value = ActiveCallUiState(
            stage = CallStage.INCOMING,
            contactId = contact.id,
            contactName = contact.name,
            contactPhone = contact.phone,
            isVideo = isVideo,
            isSpeakerOn = isVideo,
            isCameraOn = isVideo,
            useFrontCamera = true,
            elapsedSec = 0
        )
    }

    fun acceptIncomingCall() {
        val current = _callState.value
        if (current.stage != CallStage.INCOMING) return
        callTimerJob?.cancel()
        _callState.value = current.copy(stage = CallStage.CONNECTED, elapsedSec = 0)
        applyAudioRouting(muted = current.isMuted, speaker = current.isSpeakerOn)
        callTimerJob = viewModelScope.launch {
            while (_callState.value.stage == CallStage.CONNECTED) {
                delay(1000)
                _callState.value = _callState.value.copy(elapsedSec = _callState.value.elapsedSec + 1)
            }
        }
    }

    fun rejectIncomingCall() {
        val current = _callState.value
        callTimerJob?.cancel()
        _callState.value = ActiveCallUiState()
        resetAudioRouting()
        if (current.contactName.isNotBlank()) {
            viewModelScope.launch {
                repository.logCall(
                    contactId = current.contactId,
                    contactName = current.contactName,
                    contactPhone = current.contactPhone,
                    isVideo = current.isVideo,
                    direction = CallDirection.MISSED,
                    durationSec = 0
                )
            }
        }
    }

    fun endActiveCall() {
        val current = _callState.value
        callTimerJob?.cancel()
        _callState.value = ActiveCallUiState()
        resetAudioRouting()
        if (current.contactName.isNotBlank()) {
            val direction = if (current.stage == CallStage.INCOMING) CallDirection.MISSED else CallDirection.OUTGOING
            viewModelScope.launch {
                repository.logCall(
                    contactId = current.contactId,
                    contactName = current.contactName,
                    contactPhone = current.contactPhone,
                    isVideo = current.isVideo,
                    direction = direction,
                    durationSec = current.elapsedSec
                )
            }
        }
    }

    fun toggleCallMute() {
        val nextMuted = !_callState.value.isMuted
        _callState.value = _callState.value.copy(isMuted = nextMuted)
        applyAudioRouting(muted = nextMuted, speaker = _callState.value.isSpeakerOn)
    }

    fun toggleCallSpeaker() {
        val nextSpeaker = !_callState.value.isSpeakerOn
        _callState.value = _callState.value.copy(isSpeakerOn = nextSpeaker)
        applyAudioRouting(muted = _callState.value.isMuted, speaker = nextSpeaker)
    }

    fun toggleCallCamera() {
        _callState.value = _callState.value.copy(isCameraOn = !_callState.value.isCameraOn)
    }

    fun switchCallCamera() {
        _callState.value = _callState.value.copy(useFrontCamera = !_callState.value.useFrontCamera)
    }

    fun clearCallHistory() {
        viewModelScope.launch {
            repository.clearCallHistory()
            _uiMessage.emit("Call history cleared")
        }
    }

    private fun applyAudioRouting(muted: Boolean, speaker: Boolean) {
        try {
            val am = getApplication<Application>().getSystemService(Context.AUDIO_SERVICE) as AudioManager
            am.mode = AudioManager.MODE_IN_COMMUNICATION
            am.isMicrophoneMute = muted
            @Suppress("DEPRECATION")
            am.isSpeakerphoneOn = speaker
        } catch (_: Exception) {
        }
    }

    private fun resetAudioRouting() {
        try {
            val am = getApplication<Application>().getSystemService(Context.AUDIO_SERVICE) as AudioManager
            am.isMicrophoneMute = false
            @Suppress("DEPRECATION")
            am.isSpeakerphoneOn = false
            am.mode = AudioManager.MODE_NORMAL
        } catch (_: Exception) {
        }
    }

    // --- Smart Alarms ---

    fun getAlarmSounds(): List<AlarmSoundOption> =
        SmartAlarmScheduler.getAvailableAlarmSounds(getApplication())

    fun previewAlarmSound(uriString: String) {
        AlarmAudioPlayer.previewSound(getApplication(), uriString)
    }

    fun stopAlarmPreview() {
        AlarmAudioPlayer.stopRinging()
    }

    fun saveAndScheduleAlarm(
        existingId: Long = 0L,
        title: String,
        hour: Int,
        minute: Int,
        repeatDaysMask: Int,
        soundUri: String,
        soundTitle: String,
        category: AlarmCategory,
        linkedContact: ContactEntity?,
        taskNote: String,
        snoozeMinutes: Int
    ) {
        viewModelScope.launch {
            val app = getApplication<Application>()
            val draft = SmartAlarmEntity(
                id = existingId,
                title = title.trim().ifEmpty { category.label },
                hour = hour,
                minute = minute,
                repeatDaysMask = repeatDaysMask,
                enabled = true,
                soundUri = soundUri,
                soundTitle = soundTitle,
                category = category,
                linkedContactId = linkedContact?.id,
                linkedContactName = linkedContact?.name,
                linkedContactPhone = linkedContact?.phone,
                taskNote = taskNote.trim(),
                snoozeMinutes = snoozeMinutes
            )
            val savedId = repository.saveAlarm(draft)
            val savedAlarm = draft.copy(id = savedId)
            val triggerAt = SmartAlarmScheduler.scheduleAlarm(app, savedAlarm)
            repository.updateAlarm(savedAlarm.copy(nextTriggerMillis = triggerAt))
            _uiMessage.emit("Alarm set for ${String.format("%02d:%02d", hour, minute)}")
        }
    }

    fun toggleAlarm(alarm: SmartAlarmEntity, enabled: Boolean) {
        viewModelScope.launch {
            val app = getApplication<Application>()
            if (enabled) {
                val triggerAt = SmartAlarmScheduler.scheduleAlarm(app, alarm.copy(enabled = true))
                repository.updateAlarm(alarm.copy(enabled = true, nextTriggerMillis = triggerAt))
                _uiMessage.emit("Alarm enabled")
            } else {
                SmartAlarmScheduler.cancelAlarm(app, alarm.id)
                repository.updateAlarm(alarm.copy(enabled = false, nextTriggerMillis = 0L))
                _uiMessage.emit("Alarm turned off")
            }
        }
    }

    fun testAlarmInFiveSeconds(alarm: SmartAlarmEntity) {
        val app = getApplication<Application>()
        SmartAlarmScheduler.scheduleQuickTest(app, alarm, delaySeconds = 5)
        viewModelScope.launch {
            _uiMessage.emit("\"${alarm.title}\" will ring in 5 seconds")
        }
    }

    fun deleteAlarm(alarm: SmartAlarmEntity) {
        viewModelScope.launch {
            SmartAlarmScheduler.cancelAlarm(getApplication(), alarm.id)
            repository.deleteAlarm(alarm.id)
            _uiMessage.emit("Alarm deleted")
        }
    }

    override fun onCleared() {
        super.onCleared()
        voicePlayer.stop()
        voiceRecorder.stopAndDiscard()
        AlarmAudioPlayer.stopRinging()
    }
}
