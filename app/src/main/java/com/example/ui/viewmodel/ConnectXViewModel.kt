package com.example.ui.viewmodel

import android.content.Context
import android.media.AudioManager
import android.net.Uri
import android.provider.OpenableColumns
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.alarm.AlarmAudioPlayer
import com.example.alarm.AlarmSoundOption
import com.example.alarm.SmartAlarmScheduler
import com.example.calls.CallNotificationHelper
import com.example.data.firebase.FirestoreCall
import com.example.data.firebase.FirestoreCallLog
import com.example.data.firebase.FirestoreCallSignalingRepository
import com.example.data.firebase.FirestoreChat
import com.example.data.firebase.FirestoreChatRepository
import com.example.data.firebase.FirestoreContact
import com.example.data.firebase.FirestoreMessage
import com.example.data.firebase.FirestoreUserProfile
import com.example.data.firebase.UiState
import com.example.data.local.AlarmCategory
import com.example.data.local.CallDirection
import com.example.data.local.ConnectXDatabase
import com.example.data.local.MessageType
import com.example.data.local.SmartAlarmDao
import com.example.data.local.SmartAlarmEntity
import com.example.data.local.ThemeMode
import com.example.data.local.UserPreferencesRepository
import com.example.media.VoicePlaybackState
import com.example.media.VoicePlayerHelper
import com.example.media.VoiceRecorderHelper
import com.example.webrtc.WebRtcCallEngine
import com.example.webrtc.WebRtcConnectionState
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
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
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlin.math.abs

enum class CallStage {
    IDLE, OUTGOING, INCOMING, CONNECTED
}

data class ActiveCallUiState(
    val stage: CallStage = CallStage.IDLE,
    val callId: String? = null,
    val peerUid: String? = null,
    val contactName: String = "",
    val isOutgoing: Boolean = true,
    val isVideo: Boolean = false,
    val isMuted: Boolean = false,
    val isSpeakerOn: Boolean = false,
    val isCameraOn: Boolean = true,
    val useFrontCamera: Boolean = true,
    val connectionNote: String? = null,
    val elapsedSec: Int = 0,
    val offerSdp: String? = null
)

class ConnectXViewModel(
    private val chatRepository: FirestoreChatRepository,
    private val callRepository: FirestoreCallSignalingRepository,
    private val alarmDao: SmartAlarmDao,
    private val userPrefs: UserPreferencesRepository,
    val webRtcEngine: WebRtcCallEngine,
    private val appContext: Context,
    val currentUserId: String
) : ViewModel() {

    private val voiceRecorder = VoiceRecorderHelper(appContext)
    private val voicePlayer = VoicePlayerHelper(appContext, viewModelScope)

    val themeMode: StateFlow<ThemeMode> = userPrefs.userProfile
        .map { it.themeMode }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), ThemeMode.DARK)

    val myProfile: StateFlow<FirestoreUserProfile?> = chatRepository.observeMyProfile(currentUserId)
        .catch { error ->
            unwrapFirestoreErrorOrRethrow(error)
            emit(null)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val contactsState: StateFlow<UiState<List<FirestoreContact>>> = chatRepository.observeContacts(currentUserId)
        .map<List<FirestoreContact>, UiState<List<FirestoreContact>>> { UiState.Success(it) }
        .catch { error ->
            val msg = unwrapFirestoreErrorOrRethrow(error)
            emit(UiState.Error(msg))
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), UiState.Loading)

    val chatsState: StateFlow<UiState<List<FirestoreChat>>> = chatRepository.observeChats(currentUserId)
        .map<List<FirestoreChat>, UiState<List<FirestoreChat>>> { UiState.Success(it) }
        .catch { error ->
            val msg = unwrapFirestoreErrorOrRethrow(error)
            emit(UiState.Error(msg))
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), UiState.Loading)

    val callLogsState: StateFlow<UiState<List<FirestoreCallLog>>> = chatRepository.observeCallLogs(currentUserId)
        .map<List<FirestoreCallLog>, UiState<List<FirestoreCallLog>>> { UiState.Success(it) }
        .catch { error ->
            val msg = unwrapFirestoreErrorOrRethrow(error)
            emit(UiState.Error(msg))
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), UiState.Loading)

    val alarms: StateFlow<List<SmartAlarmEntity>> = alarmDao.observeAllAlarms()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val enabledAlarms: StateFlow<List<SmartAlarmEntity>> = alarmDao.observeEnabledAlarms()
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

    private val _activeOpenChatId = MutableStateFlow<String?>(null)

    private var callTimerJob: Job? = null
    private var callDocJob: Job? = null
    private var iceObserverJob: Job? = null
    private var ringTimeoutJob: Job? = null
    private var recordingTimerJob: Job? = null
    private val processedCandidateIds = mutableSetOf<String>()
    private val seenIncomingCallIds = mutableSetOf<String>()
    private var pendingAutoAcceptCallId: String? = null

    init {
        viewModelScope.launch {
            chatRepository.ensureUserBootstrapped().onFailure { err ->
                _uiMessage.emit(err.localizedMessage ?: "Failed to sync profile with Firestore")
            }
        }
        setupWebRtcListener()
        observeIncomingCalls()
    }

    private fun unwrapFirestoreErrorOrRethrow(error: Throwable): String {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        return firestoreError?.localizedMessage
            ?: error.localizedMessage
            ?: "Unable to load data from Cloud Firestore."
    }

    private fun setupWebRtcListener() {
        webRtcEngine.setListener(object : WebRtcCallEngine.Listener {
            override fun onLocalIceCandidate(sdpMid: String, sdpMLineIndex: Int, candidate: String) {
                val call = _callState.value
                val callId = call.callId ?: return
                val peerUid = call.peerUid ?: return
                val members = if (call.isOutgoing) listOf(currentUserId, peerUid) else listOf(peerUid, currentUserId)
                viewModelScope.launch {
                    callRepository.sendIceCandidate(
                        callId = callId,
                        senderId = currentUserId,
                        memberUids = members,
                        sdpMid = sdpMid,
                        sdpMLineIndex = sdpMLineIndex,
                        candidate = candidate
                    )
                }
            }

            override fun onConnectionStateChanged(state: WebRtcConnectionState, errorReason: String?) {
                when (state) {
                    WebRtcConnectionState.CONNECTING -> {
                        if (_callState.value.stage != CallStage.IDLE) {
                            _callState.value = _callState.value.copy(connectionNote = "Connecting WebRTC...")
                        }
                    }

                    WebRtcConnectionState.CONNECTED -> {
                        if (_callState.value.stage != CallStage.IDLE && _callState.value.stage != CallStage.CONNECTED) {
                            _callState.value = _callState.value.copy(
                                stage = CallStage.CONNECTED,
                                connectionNote = "Encrypted P2P Audio/Video Connected"
                            )
                            startCallDurationTimer()
                        } else if (_callState.value.stage == CallStage.CONNECTED) {
                            _callState.value = _callState.value.copy(connectionNote = "Connected")
                        }
                    }

                    WebRtcConnectionState.DISCONNECTED -> {
                        if (_callState.value.stage != CallStage.IDLE) {
                            _callState.value = _callState.value.copy(
                                connectionNote = errorReason ?: "Connection interrupted..."
                            )
                        }
                    }

                    WebRtcConnectionState.FAILED -> {
                        viewModelScope.launch {
                            _uiMessage.emit(errorReason ?: "Call failed due to a network error.")
                            endActiveCall(statusOverride = "ENDED")
                        }
                    }

                    WebRtcConnectionState.IDLE -> Unit
                }
            }
        })
    }

    private fun observeIncomingCalls() {
        viewModelScope.launch {
            callRepository.observeIncomingCalls(currentUserId)
                .catch { error ->
                    unwrapFirestoreErrorOrRethrow(error)
                }
                .collectLatest { incomingList ->
                    val current = _callState.value
                    val topIncoming = incomingList.firstOrNull()

                    if (current.stage == CallStage.INCOMING && current.callId != null) {
                        val stillRinging = incomingList.any { it.id == current.callId }
                        if (!stillRinging) {
                            CallNotificationHelper.dismissIncomingCallNotification(appContext)
                        }
                    }

                    if (current.stage == CallStage.IDLE && topIncoming != null && topIncoming.id !in seenIncomingCallIds) {
                        seenIncomingCallIds.add(topIncoming.id)
                        _callState.value = ActiveCallUiState(
                            stage = CallStage.INCOMING,
                            callId = topIncoming.id,
                            peerUid = topIncoming.callerId,
                            contactName = topIncoming.callerName,
                            isOutgoing = false,
                            isVideo = topIncoming.videoCall,
                            isSpeakerOn = topIncoming.videoCall,
                            isCameraOn = topIncoming.videoCall,
                            connectionNote = "Incoming WebRTC Call",
                            offerSdp = topIncoming.offerSdp
                        )
                        CallNotificationHelper.showIncomingCallNotification(
                            context = appContext,
                            callId = topIncoming.id,
                            callerName = topIncoming.callerName,
                            isVideo = topIncoming.videoCall
                        )
                        observeCallSignaling(topIncoming)
                        if (pendingAutoAcceptCallId == topIncoming.id) {
                            pendingAutoAcceptCallId = null
                            acceptIncomingCall()
                        }
                    }
                }
        }
    }

    fun handleIncomingCallNotificationIntent(callId: String, action: String) {
        if (action == CallNotificationHelper.ACTION_ACCEPT) {
            if (_callState.value.stage == CallStage.INCOMING && _callState.value.callId == callId) {
                acceptIncomingCall()
            } else {
                pendingAutoAcceptCallId = callId
            }
        }
    }

    // --- Profile & Settings ---

    fun updateProfile(name: String, phoneNumber: String, about: String) {
        viewModelScope.launch {
            val code = myProfile.value?.connectCode ?: chatRepository.deriveConnectCode(currentUserId)
            val result = chatRepository.updateMyProfile(
                uid = currentUserId,
                connectCode = code,
                displayName = name,
                phoneNumber = phoneNumber,
                about = about
            )
            result.onSuccess {
                _uiMessage.emit("Profile synced to Firebase")
            }.onFailure { err ->
                _uiMessage.emit(err.localizedMessage ?: "Failed to update profile")
            }
        }
    }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch {
            userPrefs.setThemeMode(mode)
        }
    }

    suspend fun prepareSignOut() {
        voicePlayer.stop()
        voiceRecorder.stopAndDiscard()
        if (_callState.value.stage != CallStage.IDLE) {
            endActiveCall()
        }
        chatRepository.setOnlineStatus(currentUserId, online = false)
    }

    // --- Contacts & Chats ---

    fun addContactByCode(connectCode: String, onAdded: (FirestoreContact) -> Unit = {}) {
        viewModelScope.launch {
            chatRepository.addContactByCode(currentUserId, connectCode)
                .onSuccess { contact ->
                    _uiMessage.emit("Added ${contact.displayName} (${contact.connectCode})")
                    onAdded(contact)
                }
                .onFailure { err ->
                    _uiMessage.emit(err.localizedMessage ?: "Could not add contact")
                }
        }
    }

    fun removeContact(contact: FirestoreContact) {
        viewModelScope.launch {
            chatRepository.removeContact(currentUserId, contact.uid)
                .onSuccess { _uiMessage.emit("Removed ${contact.displayName}") }
                .onFailure { err -> _uiMessage.emit(err.localizedMessage ?: "Failed to remove contact") }
        }
    }

    fun openChatWithContact(contact: FirestoreContact, onChatReady: (String) -> Unit) {
        viewModelScope.launch {
            val myName = myProfile.value?.displayName ?: "ConnectX User"
            chatRepository.getOrCreateDirectChat(currentUserId, myName, contact)
                .onSuccess { chatId -> onChatReady(chatId) }
                .onFailure { err -> _uiMessage.emit(err.localizedMessage ?: "Failed to open chat") }
        }
    }

    fun openChatWithPeerUid(peerUid: String, peerName: String, onChatReady: (String) -> Unit) {
        val existingContact = (contactsState.value as? UiState.Success)?.data?.firstOrNull { it.uid == peerUid }
        val contact = existingContact ?: FirestoreContact(
            id = peerUid,
            uid = peerUid,
            displayName = peerName.ifBlank { "ConnectX User" },
            connectCode = chatRepository.deriveConnectCode(peerUid)
        )
        openChatWithContact(contact, onChatReady)
    }

    fun createGroupChat(title: String, members: List<FirestoreContact>, onChatReady: (String) -> Unit) {
        viewModelScope.launch {
            val myName = myProfile.value?.displayName ?: "ConnectX User"
            chatRepository.createGroupChat(currentUserId, myName, title, members)
                .onSuccess { chatId ->
                    _uiMessage.emit("Group \"$title\" created")
                    onChatReady(chatId)
                }
                .onFailure { err -> _uiMessage.emit(err.localizedMessage ?: "Failed to create group") }
        }
    }

    fun deleteChat(chatId: String) {
        viewModelScope.launch {
            chatRepository.deleteChat(chatId, currentUserId)
                .onSuccess { _uiMessage.emit("Conversation deleted") }
                .onFailure { err -> _uiMessage.emit(err.localizedMessage ?: "Only the creator can delete this chat") }
        }
    }

    fun setActiveOpenChat(chatId: String?) {
        _activeOpenChatId.value = chatId
    }

    fun observeChat(chatId: String): Flow<FirestoreChat?> =
        chatRepository.observeChat(chatId, currentUserId)
            .catch { error ->
                unwrapFirestoreErrorOrRethrow(error)
                emit(null)
            }

    fun observeMessages(chatId: String): Flow<List<FirestoreMessage>> =
        chatRepository.observeMessages(chatId, currentUserId)
            .onEach { messages ->
                val isCurrentlyOpen = _activeOpenChatId.value == chatId
                val needsReceiptUpdate = messages.any { msg ->
                    msg.senderId != currentUserId &&
                        ((isCurrentlyOpen && msg.status != "READ") || (!isCurrentlyOpen && msg.status == "SENT"))
                }
                if (needsReceiptUpdate) {
                    viewModelScope.launch {
                        chatRepository.markMessagesReceived(
                            chatId = chatId,
                            uid = currentUserId,
                            messages = messages,
                            markAsRead = isCurrentlyOpen
                        )
                    }
                }
            }
            .catch { error ->
                unwrapFirestoreErrorOrRethrow(error)
                emit(emptyList())
            }

    fun sendTextMessage(chat: FirestoreChat, text: String) {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return
        viewModelScope.launch {
            val senderName = myProfile.value?.displayName ?: "ConnectX User"
            chatRepository.sendMessage(
                chatId = chat.id,
                uid = currentUserId,
                senderName = senderName,
                memberUids = chat.memberUids,
                type = MessageType.TEXT,
                textContent = trimmed
            ).onFailure { err ->
                _uiMessage.emit(err.localizedMessage ?: "Failed to send message")
            }
        }
    }

    fun sendMediaMessage(chat: FirestoreChat, uri: Uri, isVideo: Boolean) {
        viewModelScope.launch {
            val senderName = myProfile.value?.displayName ?: "ConnectX User"
            val (name, size) = queryFileMeta(uri)
            val label = name ?: if (isVideo) "Video clip" else "Photo"
            chatRepository.sendMessage(
                chatId = chat.id,
                uid = currentUserId,
                senderName = senderName,
                memberUids = chat.memberUids,
                type = if (isVideo) MessageType.VIDEO else MessageType.IMAGE,
                textContent = if (isVideo) "Shared video: $label" else "Shared photo: $label",
                mediaUrl = null,
                fileName = label,
                fileSizeBytes = size
            ).onFailure { err ->
                _uiMessage.emit(err.localizedMessage ?: "Failed to send attachment")
            }
        }
    }

    fun sendDocumentMessage(chat: FirestoreChat, uri: Uri) {
        viewModelScope.launch {
            val senderName = myProfile.value?.displayName ?: "ConnectX User"
            val (name, size) = queryFileMeta(uri)
            val docName = name ?: "Document"
            chatRepository.sendMessage(
                chatId = chat.id,
                uid = currentUserId,
                senderName = senderName,
                memberUids = chat.memberUids,
                type = MessageType.DOCUMENT,
                textContent = "Shared document: $docName",
                mediaUrl = null,
                fileName = docName,
                fileSizeBytes = size
            ).onFailure { err ->
                _uiMessage.emit(err.localizedMessage ?: "Failed to share document")
            }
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

    fun stopAndSendVoiceRecording(chat: FirestoreChat) {
        if (!_isRecordingVoice.value) return
        _isRecordingVoice.value = false
        recordingTimerJob?.cancel()
        val result = voiceRecorder.stopAndSave()
        _recordingSeconds.value = 0
        if (result == null) {
            viewModelScope.launch { _uiMessage.emit("Voice note too short") }
            return
        }
        val (_, durationSec) = result
        viewModelScope.launch {
            val senderName = myProfile.value?.displayName ?: "ConnectX User"
            chatRepository.sendMessage(
                chatId = chat.id,
                uid = currentUserId,
                senderName = senderName,
                memberUids = chat.memberUids,
                type = MessageType.VOICE,
                textContent = "Voice note (${durationSec}s)",
                mediaUrl = null,
                voiceDurationSec = durationSec.toLong()
            ).onFailure { err ->
                _uiMessage.emit(err.localizedMessage ?: "Failed to send voice note")
            }
        }
    }

    fun cancelVoiceRecording() {
        _isRecordingVoice.value = false
        recordingTimerJob?.cancel()
        _recordingSeconds.value = 0
        voiceRecorder.stopAndDiscard()
    }

    fun toggleVoicePlayback(messageId: String, uriString: String?) {
        if (uriString.isNullOrBlank()) {
            viewModelScope.launch {
                _uiMessage.emit("Binary audio playback across devices requires Firebase Storage.")
            }
            return
        }
        voicePlayer.togglePlay(messageId, uriString)
    }

    private fun queryFileMeta(uri: Uri): Pair<String?, Long> {
        var name: String? = null
        var size = 0L
        try {
            appContext.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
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

    // --- Real WebRTC Voice & Video Calling ---

    fun startOutgoingCall(peerUid: String, peerName: String, isVideo: Boolean) {
        if (_callState.value.stage != CallStage.IDLE) return
        if (peerUid.isBlank() || peerUid == currentUserId) {
            viewModelScope.launch { _uiMessage.emit("Select another ConnectX user to call") }
            return
        }

        viewModelScope.launch {
            cleanupCallJobs()
            processedCandidateIds.clear()

            if (!webRtcEngine.startSession(isVideo)) {
                _uiMessage.emit("Failed to initialize WebRTC media session. Check microphone/camera permissions.")
                return@launch
            }

            _callState.value = ActiveCallUiState(
                stage = CallStage.OUTGOING,
                peerUid = peerUid,
                contactName = peerName,
                isOutgoing = true,
                isVideo = isVideo,
                isSpeakerOn = isVideo,
                isCameraOn = isVideo,
                connectionNote = "Creating WebRTC offer..."
            )
            applyAudioRouting(muted = false, speaker = isVideo)

            val offerResult = webRtcEngine.createOffer()
            if (offerResult.isFailure) {
                _uiMessage.emit(offerResult.exceptionOrNull()?.localizedMessage ?: "Failed to create WebRTC offer")
                resetCallUiAndEngine()
                return@launch
            }

            val myName = myProfile.value?.displayName ?: "ConnectX User"
            val callCreateResult = callRepository.createOutgoingCall(
                callerId = currentUserId,
                callerName = myName,
                calleeId = peerUid,
                calleeName = peerName,
                videoCall = isVideo,
                offerSdp = offerResult.getOrThrow()
            )
            if (callCreateResult.isFailure) {
                _uiMessage.emit(callCreateResult.exceptionOrNull()?.localizedMessage ?: "Failed to signal call")
                resetCallUiAndEngine()
                return@launch
            }

            val callId = callCreateResult.getOrThrow()
            seenIncomingCallIds.add(callId)
            _callState.value = _callState.value.copy(
                callId = callId,
                connectionNote = "Ringing..."
            )

            observeCallDocument(callId)
            observeIceCandidates(callId)

            ringTimeoutJob = viewModelScope.launch {
                delay(45_000L)
                if (_callState.value.callId == callId && _callState.value.stage == CallStage.OUTGOING) {
                    _uiMessage.emit("No answer from $peerName")
                    endActiveCall(statusOverride = "MISSED")
                }
            }
        }
    }

    private fun observeCallSignaling(call: FirestoreCall) {
        observeCallDocument(call.id)
        observeIceCandidates(call.id)
    }

    private fun observeCallDocument(callId: String) {
        callDocJob?.cancel()
        callDocJob = viewModelScope.launch {
            callRepository.observeCall(callId, currentUserId)
                .catch { error ->
                    val msg = unwrapFirestoreErrorOrRethrow(error)
                    _uiMessage.emit(msg)
                }
                .collectLatest { callDoc ->
                    if (callDoc == null) return@collectLatest
                    val current = _callState.value
                    if (current.callId != callId) return@collectLatest

                    // Keep latest offer SDP if incoming
                    if (!callDoc.offerSdp.isNullOrBlank() && current.offerSdp.isNullOrBlank()) {
                        _callState.value = _callState.value.copy(offerSdp = callDoc.offerSdp)
                    }

                    // Caller receives callee's answer
                    if (current.isOutgoing && callDoc.status == "ACCEPTED" && !callDoc.answerSdp.isNullOrBlank()) {
                        ringTimeoutJob?.cancel()
                        val res = webRtcEngine.setRemoteAnswer(callDoc.answerSdp)
                        if (res.isFailure) {
                            _uiMessage.emit(res.exceptionOrNull()?.localizedMessage ?: "Failed to connect remote answer")
                            endActiveCall(statusOverride = "ENDED")
                            return@collectLatest
                        }
                        if (_callState.value.stage == CallStage.OUTGOING) {
                            _callState.value = _callState.value.copy(
                                stage = CallStage.CONNECTED,
                                connectionNote = "Connecting media..."
                            )
                            startCallDurationTimer()
                        }
                    }

                    // Handle remote termination
                    when (callDoc.status) {
                        "REJECTED" -> {
                            CallNotificationHelper.dismissIncomingCallNotification(appContext)
                            if (current.isOutgoing) {
                                _uiMessage.emit("${current.contactName} declined the call")
                            }
                            finishAndLogRemoteTermination(current, CallDirection.MISSED)
                        }
                        "ENDED", "MISSED" -> {
                            CallNotificationHelper.dismissIncomingCallNotification(appContext)
                            val dir = when {
                                current.elapsedSec > 0 && current.isOutgoing -> CallDirection.OUTGOING
                                current.elapsedSec > 0 && !current.isOutgoing -> CallDirection.INCOMING
                                else -> CallDirection.MISSED
                            }
                            if (current.stage == CallStage.CONNECTED) {
                                _uiMessage.emit("Call ended")
                            }
                            finishAndLogRemoteTermination(current, dir)
                        }
                    }
                }
        }
    }

    private fun observeIceCandidates(callId: String) {
        iceObserverJob?.cancel()
        iceObserverJob = viewModelScope.launch {
            callRepository.observeRemoteIceCandidates(callId, currentUserId)
                .catch { error -> unwrapFirestoreErrorOrRethrow(error) }
                .collectLatest { candidates ->
                    candidates.forEach { item ->
                        if (item.id.isNotBlank() && processedCandidateIds.add(item.id)) {
                            webRtcEngine.addRemoteIceCandidate(
                                sdpMid = item.sdpMid,
                                sdpMLineIndex = item.sdpMLineIndex.toInt(),
                                candidate = item.candidate
                            )
                        }
                    }
                }
        }
    }

    fun acceptIncomingCall() {
        val current = _callState.value
        if (current.stage != CallStage.INCOMING) return
        val callId = current.callId ?: return
        val offerSdp = current.offerSdp
        if (offerSdp.isNullOrBlank()) {
            viewModelScope.launch { _uiMessage.emit("Waiting for call offer SDP...") }
            return
        }

        CallNotificationHelper.dismissIncomingCallNotification(appContext)
        viewModelScope.launch {
            processedCandidateIds.clear()
            if (!webRtcEngine.startSession(current.isVideo)) {
                _uiMessage.emit("Unable to start audio/camera for WebRTC call")
                rejectIncomingCall()
                return@launch
            }

            applyAudioRouting(muted = current.isMuted, speaker = current.isSpeakerOn)
            _callState.value = current.copy(
                stage = CallStage.CONNECTED,
                connectionNote = "Connecting WebRTC...",
                elapsedSec = 0
            )

            val answerRes = webRtcEngine.acceptOfferAndCreateAnswer(offerSdp)
            if (answerRes.isFailure) {
                _uiMessage.emit(answerRes.exceptionOrNull()?.localizedMessage ?: "Failed to answer WebRTC call")
                endActiveCall(statusOverride = "ENDED")
                return@launch
            }

            callRepository.acceptCall(callId, answerRes.getOrThrow())
                .onFailure { err ->
                    _uiMessage.emit(err.localizedMessage ?: "Failed to send WebRTC answer")
                    endActiveCall(statusOverride = "ENDED")
                    return@launch
                }

            startCallDurationTimer()
        }
    }

    fun rejectIncomingCall() {
        val current = _callState.value
        val callId = current.callId
        CallNotificationHelper.dismissIncomingCallNotification(appContext)
        cleanupCallJobs()
        resetCallUiAndEngine()
        viewModelScope.launch {
            if (!callId.isNullOrBlank()) {
                callRepository.updateCallStatus(callId, "REJECTED")
            }
            if (!current.peerUid.isNullOrBlank()) {
                chatRepository.logCall(
                    uid = currentUserId,
                    contactId = current.peerUid,
                    contactName = current.contactName,
                    videoCall = current.isVideo,
                    direction = CallDirection.MISSED,
                    durationSec = 0
                )
            }
        }
    }

    fun endActiveCall(statusOverride: String? = null) {
        val current = _callState.value
        val callId = current.callId
        CallNotificationHelper.dismissIncomingCallNotification(appContext)
        cleanupCallJobs()
        resetCallUiAndEngine()

        val statusToWrite = statusOverride ?: if (current.stage == CallStage.CONNECTED || current.elapsedSec > 0) {
            "ENDED"
        } else if (current.isOutgoing) {
            "MISSED"
        } else {
            "REJECTED"
        }

        val direction = when {
            current.elapsedSec > 0 && current.isOutgoing -> CallDirection.OUTGOING
            current.elapsedSec > 0 && !current.isOutgoing -> CallDirection.INCOMING
            current.isOutgoing -> CallDirection.OUTGOING
            else -> CallDirection.MISSED
        }

        viewModelScope.launch {
            if (!callId.isNullOrBlank()) {
                callRepository.updateCallStatus(callId, statusToWrite)
            }
            if (!current.peerUid.isNullOrBlank()) {
                chatRepository.logCall(
                    uid = currentUserId,
                    contactId = current.peerUid,
                    contactName = current.contactName,
                    videoCall = current.isVideo,
                    direction = direction,
                    durationSec = current.elapsedSec
                )
            }
        }
    }

    private fun finishAndLogRemoteTermination(current: ActiveCallUiState, direction: CallDirection) {
        cleanupCallJobs()
        resetCallUiAndEngine()
        if (!current.peerUid.isNullOrBlank()) {
            viewModelScope.launch {
                chatRepository.logCall(
                    uid = currentUserId,
                    contactId = current.peerUid,
                    contactName = current.contactName,
                    videoCall = current.isVideo,
                    direction = direction,
                    durationSec = current.elapsedSec
                )
            }
        }
    }

    private fun startCallDurationTimer() {
        callTimerJob?.cancel()
        callTimerJob = viewModelScope.launch {
            while (_callState.value.stage == CallStage.CONNECTED) {
                delay(1000L)
                _callState.value = _callState.value.copy(elapsedSec = _callState.value.elapsedSec + 1)
            }
        }
    }

    private fun cleanupCallJobs() {
        callTimerJob?.cancel()
        callDocJob?.cancel()
        iceObserverJob?.cancel()
        ringTimeoutJob?.cancel()
        callTimerJob = null
        callDocJob = null
        iceObserverJob = null
        ringTimeoutJob = null
    }

    private fun resetCallUiAndEngine() {
        webRtcEngine.closeSessionResources()
        _callState.value = ActiveCallUiState()
        resetAudioRouting()
    }

    fun toggleCallMute() {
        val nextMuted = !_callState.value.isMuted
        _callState.value = _callState.value.copy(isMuted = nextMuted)
        webRtcEngine.setMuted(nextMuted)
        applyAudioRouting(muted = nextMuted, speaker = _callState.value.isSpeakerOn)
    }

    fun toggleCallSpeaker() {
        val nextSpeaker = !_callState.value.isSpeakerOn
        _callState.value = _callState.value.copy(isSpeakerOn = nextSpeaker)
        applyAudioRouting(muted = _callState.value.isMuted, speaker = nextSpeaker)
    }

    fun toggleCallCamera() {
        val nextCameraOn = !_callState.value.isCameraOn
        _callState.value = _callState.value.copy(isCameraOn = nextCameraOn)
        webRtcEngine.setVideoEnabled(nextCameraOn)
    }

    fun switchCallCamera() {
        _callState.value = _callState.value.copy(useFrontCamera = !_callState.value.useFrontCamera)
        webRtcEngine.switchCamera()
    }

    fun clearCallHistory() {
        viewModelScope.launch {
            chatRepository.clearCallLogs(currentUserId)
                .onSuccess { _uiMessage.emit("Call history cleared") }
                .onFailure { err -> _uiMessage.emit(err.localizedMessage ?: "Failed to clear call logs") }
        }
    }

    private fun applyAudioRouting(muted: Boolean, speaker: Boolean) {
        try {
            val am = appContext.getSystemService(Context.AUDIO_SERVICE) as AudioManager
            am.mode = AudioManager.MODE_IN_COMMUNICATION
            am.isMicrophoneMute = muted
            @Suppress("DEPRECATION")
            am.isSpeakerphoneOn = speaker
        } catch (_: Exception) {
        }
    }

    private fun resetAudioRouting() {
        try {
            val am = appContext.getSystemService(Context.AUDIO_SERVICE) as AudioManager
            am.isMicrophoneMute = false
            @Suppress("DEPRECATION")
            am.isSpeakerphoneOn = false
            am.mode = AudioManager.MODE_NORMAL
        } catch (_: Exception) {
        }
    }

    // --- Smart Alarms (Native Android AlarmManager + Room) ---

    fun getAlarmSounds(): List<AlarmSoundOption> =
        SmartAlarmScheduler.getAvailableAlarmSounds(appContext)

    fun previewAlarmSound(uriString: String) {
        AlarmAudioPlayer.previewSound(appContext, uriString)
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
        linkedContact: FirestoreContact?,
        taskNote: String,
        snoozeMinutes: Int
    ) {
        viewModelScope.launch {
            val syntheticContactId = linkedContact?.uid?.let { abs(it.hashCode().toLong()).coerceAtLeast(1L) }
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
                linkedContactId = syntheticContactId,
                linkedContactName = linkedContact?.displayName,
                linkedContactPhone = linkedContact?.uid,
                taskNote = taskNote.trim(),
                snoozeMinutes = snoozeMinutes
            )
            val savedId = if (draft.id == 0L) {
                alarmDao.insertAlarm(draft)
            } else {
                alarmDao.updateAlarm(draft)
                draft.id
            }
            val savedAlarm = draft.copy(id = savedId)
            val triggerAt = SmartAlarmScheduler.scheduleAlarm(appContext, savedAlarm)
            alarmDao.updateAlarm(savedAlarm.copy(nextTriggerMillis = triggerAt))
            _uiMessage.emit("Alarm set for ${String.format("%02d:%02d", hour, minute)}")
        }
    }

    fun toggleAlarm(alarm: SmartAlarmEntity, enabled: Boolean) {
        viewModelScope.launch {
            if (enabled) {
                val triggerAt = SmartAlarmScheduler.scheduleAlarm(appContext, alarm.copy(enabled = true))
                alarmDao.updateAlarm(alarm.copy(enabled = true, nextTriggerMillis = triggerAt))
                _uiMessage.emit("Alarm enabled")
            } else {
                SmartAlarmScheduler.cancelAlarm(appContext, alarm.id)
                alarmDao.updateAlarm(alarm.copy(enabled = false, nextTriggerMillis = 0L))
                _uiMessage.emit("Alarm turned off")
            }
        }
    }

    fun testAlarmInFiveSeconds(alarm: SmartAlarmEntity) {
        SmartAlarmScheduler.scheduleQuickTest(appContext, alarm, delaySeconds = 5)
        viewModelScope.launch {
            _uiMessage.emit("\"${alarm.title}\" will ring in 5 seconds")
        }
    }

    fun deleteAlarm(alarm: SmartAlarmEntity) {
        viewModelScope.launch {
            SmartAlarmScheduler.cancelAlarm(appContext, alarm.id)
            alarmDao.deleteAlarmById(alarm.id)
            _uiMessage.emit("Alarm deleted")
        }
    }

    override fun onCleared() {
        super.onCleared()
        cleanupCallJobs()
        voicePlayer.stop()
        voiceRecorder.stopAndDiscard()
        AlarmAudioPlayer.stopRinging()
        CallNotificationHelper.dismissIncomingCallNotification(appContext)
        webRtcEngine.release()
    }

    companion object {
        fun provideFactory(context: Context, currentUserId: String): ViewModelProvider.Factory =
            viewModelFactory {
                initializer {
                    val appCtx = context.applicationContext
                    ConnectXViewModel(
                        chatRepository = FirestoreChatRepository(appCtx),
                        callRepository = FirestoreCallSignalingRepository(appCtx),
                        alarmDao = ConnectXDatabase.getInstance(appCtx).smartAlarmDao(),
                        userPrefs = UserPreferencesRepository(appCtx),
                        webRtcEngine = WebRtcCallEngine(appCtx),
                        appContext = appCtx,
                        currentUserId = currentUserId
                    )
                }
            }
    }
}
