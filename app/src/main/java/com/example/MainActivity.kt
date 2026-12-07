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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.alarm.AlarmReceiver
import com.example.alarm.SmartAlarmScheduler
import com.example.data.local.AlarmCategory
import com.example.data.local.ContactEntity
import com.example.data.local.ThemeMode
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

class MainActivity : ComponentActivity() {
    private var pendingAlarmAction by mutableStateOf<Pair<String, Long>?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        extractAlarmAction(intent)

        setContent {
            val viewModel: ConnectXViewModel = viewModel()
            val userProfile by viewModel.userProfile.collectAsStateWithLifecycle()

            val darkTheme = when (userProfile.themeMode) {
                ThemeMode.DARK -> true
                ThemeMode.LIGHT -> false
                ThemeMode.SYSTEM -> isSystemInDarkTheme()
            }

            ConnectXTheme(darkTheme = darkTheme) {
                if (!userProfile.isAuthenticated) {
                    AuthScreen(
                        initialName = userProfile.displayName,
                        initialPhone = userProfile.phoneNumber,
                        onAuthCompleted = { name, phone, avatarUri ->
                            viewModel.completeSignIn(name, phone, avatarUri)
                        }
                    )
                } else {
                    ConnectXMainWorkspace(
                        viewModel = viewModel,
                        pendingAlarmAction = pendingAlarmAction,
                        onConsumedAlarmAction = { pendingAlarmAction = null }
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        extractAlarmAction(intent)
    }

    private fun extractAlarmAction(intent: Intent?) {
        val type = intent?.getStringExtra(AlarmReceiver.EXTRA_ACTION_TYPE) ?: return
        val contactId = intent.getLongExtra(SmartAlarmScheduler.EXTRA_CONTACT_ID, -1L)
        if (contactId > 0) {
            pendingAlarmAction = type to contactId
        }
    }
}

@Composable
private fun ConnectXMainWorkspace(
    viewModel: ConnectXViewModel,
    pendingAlarmAction: Pair<String, Long>?,
    onConsumedAlarmAction: () -> Unit
) {
    val userProfile by viewModel.userProfile.collectAsStateWithLifecycle()
    val contacts by viewModel.contacts.collectAsStateWithLifecycle()
    val chats by viewModel.chats.collectAsStateWithLifecycle()
    val callLogs by viewModel.callLogs.collectAsStateWithLifecycle()
    val alarms by viewModel.alarms.collectAsStateWithLifecycle()
    val enabledAlarms by viewModel.enabledAlarms.collectAsStateWithLifecycle()
    val callState by viewModel.callState.collectAsStateWithLifecycle()
    val voicePlayback by viewModel.voicePlaybackState.collectAsStateWithLifecycle()
    val isRecordingVoice by viewModel.isRecordingVoice.collectAsStateWithLifecycle()
    val recordingSeconds by viewModel.recordingSeconds.collectAsStateWithLifecycle()

    var currentTab by remember { mutableStateOf(MainTab.CHATS) }
    var activeChatId by remember { mutableStateOf<Long?>(null) }
    var reminderContact by remember { mutableStateOf<ContactEntity?>(null) }

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(Unit) {
        viewModel.uiMessage.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    LaunchedEffect(pendingAlarmAction, contacts) {
        val action = pendingAlarmAction ?: return@LaunchedEffect
        val contact = contacts.firstOrNull { it.id == action.second } ?: return@LaunchedEffect
        if (action.first == AlarmCategory.CALL_FRIEND.name) {
            viewModel.startOutgoingCall(contact.id, contact.name, contact.phone, isVideo = false)
            onConsumedAlarmAction()
        } else if (action.first == AlarmCategory.MESSAGE_FRIEND.name) {
            viewModel.openChatWithContact(contact) { chatId ->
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
                                        chats = chats,
                                        contacts = contacts,
                                        enabledAlarms = enabledAlarms,
                                        selectedChatId = selectedChatId,
                                        onSelectChat = { id ->
                                            activeChatId = id
                                            viewModel.clearChatUnread(id)
                                        },
                                        onStartChatWithContact = { contact ->
                                            viewModel.openChatWithContact(contact) { id -> activeChatId = id }
                                        },
                                        onCreateGroup = { title, members ->
                                            viewModel.createGroupChat(title, members) { id -> activeChatId = id }
                                        },
                                        onTogglePinChat = viewModel::togglePinChat,
                                        onDeleteChat = { id ->
                                            if (activeChatId == id) activeChatId = null
                                            viewModel.deleteChat(id)
                                        },
                                        onOpenAlarms = { currentTab = MainTab.ALARM },
                                        onToggleAlarm = viewModel::toggleAlarm,
                                        onLoadStarterWorkspace = viewModel::populateStarterWorkspace,
                                        modifier = Modifier.width(360.dp)
                                    )
                                    val chat by viewModel.observeChat(selectedChatId ?: -1L)
                                        .collectAsStateWithLifecycle(initialValue = null)
                                    val msgs by viewModel.observeMessages(selectedChatId ?: -1L)
                                        .collectAsStateWithLifecycle(initialValue = emptyList())
                                    ChatDetailScreen(
                                        chat = chat,
                                        messages = msgs,
                                        voicePlaybackState = voicePlayback,
                                        isRecordingVoice = isRecordingVoice,
                                        recordingSeconds = recordingSeconds,
                                        showBackButton = false,
                                        onBack = { activeChatId = null },
                                        onSendText = { text ->
                                            selectedChatId?.let { viewModel.sendTextMessage(it, text) }
                                        },
                                        onSendImageOrVideo = { uri, isVideo ->
                                            selectedChatId?.let { viewModel.sendMediaMessage(it, uri, isVideo) }
                                        },
                                        onSendDocument = { uri ->
                                            selectedChatId?.let { viewModel.sendDocumentMessage(it, uri) }
                                        },
                                        onStartVoiceRecording = viewModel::startVoiceRecording,
                                        onStopAndSendVoice = {
                                            selectedChatId?.let { viewModel.stopAndSendVoiceRecording(it) }
                                        },
                                        onCancelVoiceRecording = viewModel::cancelVoiceRecording,
                                        onToggleVoicePlay = viewModel::toggleVoicePlayback,
                                        onStartVoiceCall = {
                                            chat?.let { c ->
                                                val phone = contacts.firstOrNull { it.id == c.contactId }?.phone ?: ""
                                                viewModel.startOutgoingCall(c.contactId, c.title, phone, isVideo = false)
                                            }
                                        },
                                        onStartVideoCall = {
                                            chat?.let { c ->
                                                val phone = contacts.firstOrNull { it.id == c.contactId }?.phone ?: ""
                                                viewModel.startOutgoingCall(c.contactId, c.title, phone, isVideo = true)
                                            }
                                        },
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            } else if (selectedChatId != null) {
                                val chat by viewModel.observeChat(selectedChatId)
                                    .collectAsStateWithLifecycle(initialValue = null)
                                val msgs by viewModel.observeMessages(selectedChatId)
                                    .collectAsStateWithLifecycle(initialValue = emptyList())
                                ChatDetailScreen(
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
                                    onSendText = { text -> viewModel.sendTextMessage(selectedChatId, text) },
                                    onSendImageOrVideo = { uri, isVideo -> viewModel.sendMediaMessage(selectedChatId, uri, isVideo) },
                                    onSendDocument = { uri -> viewModel.sendDocumentMessage(selectedChatId, uri) },
                                    onStartVoiceRecording = viewModel::startVoiceRecording,
                                    onStopAndSendVoice = { viewModel.stopAndSendVoiceRecording(selectedChatId) },
                                    onCancelVoiceRecording = viewModel::cancelVoiceRecording,
                                    onToggleVoicePlay = viewModel::toggleVoicePlayback,
                                    onStartVoiceCall = {
                                        chat?.let { c ->
                                            val phone = contacts.firstOrNull { it.id == c.contactId }?.phone ?: ""
                                            viewModel.startOutgoingCall(c.contactId, c.title, phone, isVideo = false)
                                        }
                                    },
                                    onStartVideoCall = {
                                        chat?.let { c ->
                                            val phone = contacts.firstOrNull { it.id == c.contactId }?.phone ?: ""
                                            viewModel.startOutgoingCall(c.contactId, c.title, phone, isVideo = true)
                                        }
                                    }
                                )
                            } else {
                                ChatsScreen(
                                    chats = chats,
                                    contacts = contacts,
                                    enabledAlarms = enabledAlarms,
                                    selectedChatId = null,
                                    onSelectChat = { id ->
                                        activeChatId = id
                                        viewModel.clearChatUnread(id)
                                    },
                                    onStartChatWithContact = { contact ->
                                        viewModel.openChatWithContact(contact) { id -> activeChatId = id }
                                    },
                                    onCreateGroup = { title, members ->
                                        viewModel.createGroupChat(title, members) { id -> activeChatId = id }
                                    },
                                    onTogglePinChat = viewModel::togglePinChat,
                                    onDeleteChat = viewModel::deleteChat,
                                    onOpenAlarms = { currentTab = MainTab.ALARM },
                                    onToggleAlarm = viewModel::toggleAlarm,
                                    onLoadStarterWorkspace = viewModel::populateStarterWorkspace
                                )
                            }
                        }

                        MainTab.CALLS -> CallsScreen(
                            callLogs = callLogs,
                            contacts = contacts,
                            onStartVoiceCall = { contact ->
                                viewModel.startOutgoingCall(contact.id, contact.name, contact.phone, isVideo = false)
                            },
                            onStartVideoCall = { contact ->
                                viewModel.startOutgoingCall(contact.id, contact.name, contact.phone, isVideo = true)
                            },
                            onTestIncomingCall = viewModel::triggerIncomingCallTest,
                            onCallbackLog = { log, isVideo ->
                                viewModel.startOutgoingCall(log.contactId, log.contactName, log.contactPhone, isVideo)
                            },
                            onClearHistory = viewModel::clearCallHistory,
                            onOpenContacts = { currentTab = MainTab.CONTACTS }
                        )

                        MainTab.CONTACTS -> ContactsScreen(
                            contacts = contacts,
                            onAddContact = { name, phone, about -> viewModel.addContact(name, phone, about) },
                            onDeleteContact = viewModel::deleteContact,
                            onMessageContact = { contact ->
                                viewModel.openChatWithContact(contact) { chatId ->
                                    activeChatId = chatId
                                    currentTab = MainTab.CHATS
                                }
                            },
                            onVoiceCallContact = { contact ->
                                viewModel.startOutgoingCall(contact.id, contact.name, contact.phone, isVideo = false)
                            },
                            onVideoCallContact = { contact ->
                                viewModel.startOutgoingCall(contact.id, contact.name, contact.phone, isVideo = true)
                            },
                            onSetReminderForContact = { contact ->
                                reminderContact = contact
                                currentTab = MainTab.ALARM
                            },
                            onLoadStarterContacts = viewModel::populateStarterWorkspace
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
                            userProfile = userProfile,
                            onUpdateProfile = viewModel::updateProfile,
                            onSetThemeMode = viewModel::setThemeMode,
                            onLogout = viewModel::logout
                        )
                    }
                }
            }
        }

        CallOverlay(
            callState = callState,
            onAccept = viewModel::acceptIncomingCall,
            onReject = viewModel::rejectIncomingCall,
            onEndCall = viewModel::endActiveCall,
            onToggleMute = viewModel::toggleCallMute,
            onToggleSpeaker = viewModel::toggleCallSpeaker,
            onToggleCamera = viewModel::toggleCallCamera,
            onSwitchCamera = viewModel::switchCallCamera
        )
    }
}
