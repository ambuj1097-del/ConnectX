package com.example

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.automirrored.outlined.Chat
import androidx.compose.material.icons.filled.Alarm
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Contacts
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.outlined.Alarm
import androidx.compose.material.icons.outlined.Call
import androidx.compose.material.icons.outlined.Contacts
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.alarm.AlarmReceiver
import com.example.alarm.SmartAlarmScheduler
import com.example.calls.CallNotificationHelper
import com.example.data.firebase.FirestoreContact
import com.example.data.firebase.UiState
import com.example.data.firebase.authStateFlow
import com.example.data.firebase.signOutFromFirebase
import com.example.data.local.AlarmCategory
import com.example.data.local.ThemeMode
import com.example.data.local.UserPreferencesRepository
import com.example.data.local.UserProfileState
import com.example.ui.screens.AlarmScreen
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.CallOverlay
import com.example.ui.screens.CallsScreen
import com.example.ui.screens.ChatDetailScreen
import com.example.ui.screens.ChatsScreen
import com.example.ui.screens.ContactsScreen
import com.example.ui.screens.ProfileScreen
import com.example.ui.theme.ConnectXTheme
import com.example.ui.theme.Emerald500
import com.example.ui.theme.Navy950
import com.example.ui.viewmodel.ConnectXViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.auth

enum class MainTab(
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
) {
    CHATS("Chats", Icons.AutoMirrored.Filled.Chat, Icons.AutoMirrored.Outlined.Chat),
    CALLS("Calls", Icons.Filled.Call, Icons.Outlined.Call),
    CONTACTS("Contacts", Icons.Filled.Contacts, Icons.Outlined.Contacts),
    ALARM("Alarm", Icons.Filled.Alarm, Icons.Outlined.Alarm),
    PROFILE("Profile", Icons.Filled.Person, Icons.Outlined.Person)
}

data class PendingAlarmNavigation(
    val actionType: String,
    val contactUid: String,
    val contactName: String
)

class MainActivity : ComponentActivity() {
    private var pendingAlarmAction by mutableStateOf<PendingAlarmNavigation?>(null)
    private var pendingCallAction by mutableStateOf<Pair<String, String>?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        extractIntents(intent)

        setContent {
            val context = LocalContext.current
            val prefsRepo = remember(context) { UserPreferencesRepository(context.applicationContext) }
            val prefState by prefsRepo.userProfile.collectAsStateWithLifecycle(initialValue = UserProfileState())
            val currentUser by remember { Firebase.auth.authStateFlow() }
                .collectAsStateWithLifecycle(initialValue = Firebase.auth.currentUser)

            val darkTheme = when (prefState.themeMode) {
                ThemeMode.DARK -> true
                ThemeMode.LIGHT -> false
                ThemeMode.SYSTEM -> isSystemInDarkTheme()
            }

            ConnectXTheme(darkTheme = darkTheme) {
                val user = currentUser
                if (user == null) {
                    AuthScreen(
                        onAuthSuccess = { /* Reactive authStateFlow navigates automatically */ }
                    )
                } else {
                    key(user.uid) {
                        val vm: ConnectXViewModel = viewModel(
                            key = user.uid,
                            factory = ConnectXViewModel.provideFactory(context.applicationContext, user.uid)
                        )
                        ConnectXMainWorkspace(
                            viewModel = vm,
                            pendingAlarmAction = pendingAlarmAction,
                            onConsumedAlarmAction = { pendingAlarmAction = null },
                            pendingCallAction = pendingCallAction,
                            onConsumedCallAction = { pendingCallAction = null }
                        )
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        extractIntents(intent)
    }

    private fun extractIntents(intent: Intent?) {
        if (intent == null) return

        val alarmType = intent.getStringExtra(AlarmReceiver.EXTRA_ACTION_TYPE)
        val contactUid = intent.getStringExtra(SmartAlarmScheduler.EXTRA_CONTACT_PHONE) ?: ""
        val contactName = intent.getStringExtra(SmartAlarmScheduler.EXTRA_CONTACT_NAME) ?: "Contact"
        if (!alarmType.isNullOrBlank() && contactUid.isNotBlank()) {
            pendingAlarmAction = PendingAlarmNavigation(
                actionType = alarmType,
                contactUid = contactUid,
                contactName = contactName
            )
        }

        val callId = intent.getStringExtra(CallNotificationHelper.EXTRA_CALL_ID)
        val callAction = intent.getStringExtra(CallNotificationHelper.EXTRA_CALL_ACTION)
        if (!callId.isNullOrBlank() && !callAction.isNullOrBlank()) {
            pendingCallAction = callId to callAction
        }
    }
}

@Composable
private fun ConnectXMainWorkspace(
    viewModel: ConnectXViewModel,
    pendingAlarmAction: PendingAlarmNavigation?,
    onConsumedAlarmAction: () -> Unit,
    pendingCallAction: Pair<String, String>?,
    onConsumedCallAction: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val myProfile by viewModel.myProfile.collectAsStateWithLifecycle()
    val themeMode by viewModel.themeMode.collectAsStateWithLifecycle()
    val contactsState by viewModel.contactsState.collectAsStateWithLifecycle()
    val chatsState by viewModel.chatsState.collectAsStateWithLifecycle()
    val callLogsState by viewModel.callLogsState.collectAsStateWithLifecycle()
    val alarms by viewModel.alarms.collectAsStateWithLifecycle()
    val enabledAlarms by viewModel.enabledAlarms.collectAsStateWithLifecycle()
    val callState by viewModel.callState.collectAsStateWithLifecycle()
    val voicePlayback by viewModel.voicePlaybackState.collectAsStateWithLifecycle()
    val isRecordingVoice by viewModel.isRecordingVoice.collectAsStateWithLifecycle()
    val recordingSeconds by viewModel.recordingSeconds.collectAsStateWithLifecycle()

    val contacts = (contactsState as? UiState.Success)?.data ?: emptyList()

    var currentTab by remember { mutableStateOf(MainTab.CHATS) }
    var activeChatId by remember { mutableStateOf<String?>(null) }
    var reminderContact by remember { mutableStateOf<FirestoreContact?>(null) }

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(Unit) {
        viewModel.uiMessage.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    LaunchedEffect(activeChatId) {
        viewModel.setActiveOpenChat(activeChatId)
    }

    LaunchedEffect(pendingCallAction) {
        val action = pendingCallAction ?: return@LaunchedEffect
        viewModel.handleIncomingCallNotificationIntent(action.first, action.second)
        onConsumedCallAction()
    }

    LaunchedEffect(pendingAlarmAction, contacts) {
        val action = pendingAlarmAction ?: return@LaunchedEffect
        val matched = contacts.firstOrNull { it.uid == action.contactUid }
        val peerUid = matched?.uid ?: action.contactUid
        val peerName = matched?.displayName ?: action.contactName
        if (action.actionType == AlarmCategory.CALL_FRIEND.name) {
            viewModel.startOutgoingCall(peerUid, peerName, isVideo = false)
            onConsumedAlarmAction()
        } else if (action.actionType == AlarmCategory.MESSAGE_FRIEND.name) {
            viewModel.openChatWithPeerUid(peerUid, peerName) { chatId ->
                activeChatId = chatId
                currentTab = MainTab.CHATS
            }
            onConsumedAlarmAction()
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp
        val isTwoPaneChats = maxWidth >= 780.dp

        val showBottomBar = !useRail && !(currentTab == MainTab.CHATS && activeChatId != null)

        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            bottomBar = {
                if (showBottomBar) {
                    NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                        MainTab.entries.forEach { tab ->
                            val selected = currentTab == tab
                            NavigationBarItem(
                                selected = selected,
                                onClick = {
                                    currentTab = tab
                                    if (tab != MainTab.CHATS) activeChatId = null
                                },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = tab.label
                                    )
                                },
                                label = { Text(tab.label) },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = Navy950,
                                    selectedTextColor = Emerald500,
                                    indicatorColor = Emerald500
                                ),
                                modifier = Modifier.testTag("nav_${tab.name.lowercase()}")
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useRail) {
                    NavigationRail(containerColor = MaterialTheme.colorScheme.surface) {
                        MainTab.entries.forEach { tab ->
                            val selected = currentTab == tab
                            NavigationRailItem(
                                selected = selected,
                                onClick = {
                                    currentTab = tab
                                    if (tab != MainTab.CHATS && !isTwoPaneChats) activeChatId = null
                                },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = tab.label
                                    )
                                },
                                label = { Text(tab.label) },
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = Navy950,
                                    selectedTextColor = Emerald500,
                                    indicatorColor = Emerald500
                                ),
                                modifier = Modifier.testTag("rail_${tab.name.lowercase()}")
                            )
                        }
                    }
                }

                Box(modifier = Modifier.weight(1f)) {
                    when (currentTab) {
                        MainTab.CHATS -> {
                            val selectedChatId = activeChatId
                            if (isTwoPaneChats) {
                                Row(modifier = Modifier.fillMaxSize()) {
                                    ChatsScreen(
                                        currentUserId = viewModel.currentUserId,
                                        chatsState = chatsState,
                                        contactsState = contactsState,
                                        enabledAlarms = enabledAlarms,
                                        selectedChatId = selectedChatId,
                                        onSelectChat = { id -> activeChatId = id },
                                        onStartChatWithContact = { contact ->
                                            viewModel.openChatWithContact(contact) { id -> activeChatId = id }
                                        },
                                        onCreateGroup = { title, members ->
                                            viewModel.createGroupChat(title, members) { id -> activeChatId = id }
                                        },
                                        onDeleteChat = { id ->
                                            if (activeChatId == id) activeChatId = null
                                            viewModel.deleteChat(id)
                                        },
                                        onOpenAlarms = { currentTab = MainTab.ALARM },
                                        onToggleAlarm = viewModel::toggleAlarm,
                                        onOpenContacts = { currentTab = MainTab.CONTACTS },
                                        modifier = Modifier.width(360.dp)
                                    )
                                    val chat by remember(selectedChatId) {
                                        if (selectedChatId != null) viewModel.observeChat(selectedChatId)
                                        else kotlinx.coroutines.flow.flowOf(null)
                                    }.collectAsStateWithLifecycle(initialValue = null)

                                    val msgs by remember(selectedChatId) {
                                        if (selectedChatId != null) viewModel.observeMessages(selectedChatId)
                                        else kotlinx.coroutines.flow.flowOf(emptyList())
                                    }.collectAsStateWithLifecycle(initialValue = emptyList())

                                    ChatDetailScreen(
                                        currentUserId = viewModel.currentUserId,
                                        chat = chat,
                                        messages = msgs,
                                        voicePlaybackState = voicePlayback,
                                        isRecordingVoice = isRecordingVoice,
                                        recordingSeconds = recordingSeconds,
                                        showBackButton = false,
                                        onBack = { activeChatId = null },
                                        onSendText = { text ->
                                            chat?.let { viewModel.sendTextMessage(it, text) }
                                        },
                                        onSendImageOrVideo = { uri, isVideo ->
                                            chat?.let { viewModel.sendMediaMessage(it, uri, isVideo) }
                                        },
                                        onSendDocument = { uri ->
                                            chat?.let { viewModel.sendDocumentMessage(it, uri) }
                                        },
                                        onStartVoiceRecording = viewModel::startVoiceRecording,
                                        onStopAndSendVoice = {
                                            chat?.let { viewModel.stopAndSendVoiceRecording(it) }
                                        },
                                        onCancelVoiceRecording = viewModel::cancelVoiceRecording,
                                        onToggleVoicePlay = viewModel::toggleVoicePlayback,
                                        onStartVoiceCall = {
                                            chat?.let { c ->
                                                val peerUid = c.peerUidFor(viewModel.currentUserId)
                                                if (!peerUid.isNullOrBlank()) {
                                                    viewModel.startOutgoingCall(peerUid, c.displayTitleFor(viewModel.currentUserId), isVideo = false)
                                                }
                                            }
                                        },
                                        onStartVideoCall = {
                                            chat?.let { c ->
                                                val peerUid = c.peerUidFor(viewModel.currentUserId)
                                                if (!peerUid.isNullOrBlank()) {
                                                    viewModel.startOutgoingCall(peerUid, c.displayTitleFor(viewModel.currentUserId), isVideo = true)
                                                }
                                            }
                                        },
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            } else if (selectedChatId != null) {
                                val chat by remember(selectedChatId) {
                                    viewModel.observeChat(selectedChatId)
                                }.collectAsStateWithLifecycle(initialValue = null)
                                val msgs by remember(selectedChatId) {
                                    viewModel.observeMessages(selectedChatId)
                                }.collectAsStateWithLifecycle(initialValue = emptyList())

                                ChatDetailScreen(
                                    currentUserId = viewModel.currentUserId,
                                    chat = chat,
                                    messages = msgs,
                                    voicePlaybackState = voicePlayback,
                                    isRecordingVoice = isRecordingVoice,
                                    recordingSeconds = recordingSeconds,
                                    showBackButton = true,
                                    onBack = {
                                        viewModel.cancelVoiceRecording()
                                        activeChatId = null
                                    },
                                    onSendText = { text ->
                                        chat?.let { viewModel.sendTextMessage(it, text) }
                                    },
                                    onSendImageOrVideo = { uri, isVideo ->
                                        chat?.let { viewModel.sendMediaMessage(it, uri, isVideo) }
                                    },
                                    onSendDocument = { uri ->
                                        chat?.let { viewModel.sendDocumentMessage(it, uri) }
                                    },
                                    onStartVoiceRecording = viewModel::startVoiceRecording,
                                    onStopAndSendVoice = {
                                        chat?.let { viewModel.stopAndSendVoiceRecording(it) }
                                    },
                                    onCancelVoiceRecording = viewModel::cancelVoiceRecording,
                                    onToggleVoicePlay = viewModel::toggleVoicePlayback,
                                    onStartVoiceCall = {
                                        chat?.let { c ->
                                            val peerUid = c.peerUidFor(viewModel.currentUserId)
                                            if (!peerUid.isNullOrBlank()) {
                                                viewModel.startOutgoingCall(peerUid, c.displayTitleFor(viewModel.currentUserId), isVideo = false)
                                            }
                                        }
                                    },
                                    onStartVideoCall = {
                                        chat?.let { c ->
                                            val peerUid = c.peerUidFor(viewModel.currentUserId)
                                            if (!peerUid.isNullOrBlank()) {
                                                viewModel.startOutgoingCall(peerUid, c.displayTitleFor(viewModel.currentUserId), isVideo = true)
                                            }
                                        }
                                    }
                                )
                            } else {
                                ChatsScreen(
                                    currentUserId = viewModel.currentUserId,
                                    chatsState = chatsState,
                                    contactsState = contactsState,
                                    enabledAlarms = enabledAlarms,
                                    selectedChatId = null,
                                    onSelectChat = { id -> activeChatId = id },
                                    onStartChatWithContact = { contact ->
                                        viewModel.openChatWithContact(contact) { id -> activeChatId = id }
                                    },
                                    onCreateGroup = { title, members ->
                                        viewModel.createGroupChat(title, members) { id -> activeChatId = id }
                                    },
                                    onDeleteChat = viewModel::deleteChat,
                                    onOpenAlarms = { currentTab = MainTab.ALARM },
                                    onToggleAlarm = viewModel::toggleAlarm,
                                    onOpenContacts = { currentTab = MainTab.CONTACTS }
                                )
                            }
                        }

                        MainTab.CALLS -> CallsScreen(
                            callLogsState = callLogsState,
                            contactsState = contactsState,
                            onStartVoiceCall = { contact ->
                                viewModel.startOutgoingCall(contact.uid, contact.displayName, isVideo = false)
                            },
                            onStartVideoCall = { contact ->
                                viewModel.startOutgoingCall(contact.uid, contact.displayName, isVideo = true)
                            },
                            onCallbackLog = { log, isVideo ->
                                viewModel.startOutgoingCall(log.contactId, log.contactName, isVideo)
                            },
                            onClearHistory = viewModel::clearCallHistory,
                            onOpenContacts = { currentTab = MainTab.CONTACTS }
                        )

                        MainTab.CONTACTS -> ContactsScreen(
                            myConnectCode = myProfile?.connectCode ?: "",
                            contactsState = contactsState,
                            onAddContactByCode = { code -> viewModel.addContactByCode(code) },
                            onDeleteContact = viewModel::removeContact,
                            onMessageContact = { contact ->
                                viewModel.openChatWithContact(contact) { chatId ->
                                    activeChatId = chatId
                                    currentTab = MainTab.CHATS
                                }
                            },
                            onVoiceCallContact = { contact ->
                                viewModel.startOutgoingCall(contact.uid, contact.displayName, isVideo = false)
                            },
                            onVideoCallContact = { contact ->
                                viewModel.startOutgoingCall(contact.uid, contact.displayName, isVideo = true)
                            },
                            onSetReminderForContact = { contact ->
                                reminderContact = contact
                                currentTab = MainTab.ALARM
                            }
                        )

                        MainTab.ALARM -> AlarmScreen(
                            alarms = alarms,
                            contacts = contacts,
                            preselectedContactForReminder = reminderContact,
                            onClearPreselectedContact = { reminderContact = null },
                            getAlarmSounds = viewModel::getAlarmSounds,
                            onPreviewSound = viewModel::previewAlarmSound,
                            onStopPreview = viewModel::stopAlarmPreview,
                            onSaveAlarm = viewModel::saveAndScheduleAlarm,
                            onToggleAlarm = viewModel::toggleAlarm,
                            onTestAlarm5Sec = viewModel::testAlarmInFiveSeconds,
                            onDeleteAlarm = viewModel::deleteAlarm
                        )

                        MainTab.PROFILE -> ProfileScreen(
                            profile = myProfile,
                            themeMode = themeMode,
                            onUpdateProfile = viewModel::updateProfile,
                            onSetThemeMode = viewModel::setThemeMode,
                            onLogout = {
                                signOutFromFirebase(
                                    credentialManager = credentialManager,
                                    scope = scope,
                                    onBeforeSignOut = { viewModel.prepareSignOut() }
                                )
                            }
                        )
                    }
                }
            }
        }

        CallOverlay(
            callState = callState,
            webRtcEngine = viewModel.webRtcEngine,
            onAccept = viewModel::acceptIncomingCall,
            onReject = viewModel::rejectIncomingCall,
            onEndCall = { viewModel.endActiveCall() },
            onToggleMute = viewModel::toggleCallMute,
            onToggleSpeaker = viewModel::toggleCallSpeaker,
            onToggleCamera = viewModel::toggleCallCamera,
            onSwitchCamera = viewModel::switchCallCamera
        )
    }
}
