package com.example.ui.screens

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Done
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.EmojiEmotions
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.filled.VideoFile
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.core.content.ContextCompat
import coil.compose.AsyncImage
import com.example.data.firebase.FirestoreChat
import com.example.data.firebase.FirestoreMessage
import com.example.data.local.MessageStatus
import com.example.data.local.MessageType
import com.example.media.VoicePlaybackState
import com.example.ui.components.ConnectXAvatar
import com.example.ui.components.formatDuration
import com.example.ui.components.formatTimeShort
import com.example.ui.theme.DangerRed
import com.example.ui.theme.Emerald500
import com.example.ui.theme.Emerald900
import com.example.ui.theme.Navy800
import com.example.ui.theme.Navy950
import com.example.ui.theme.ReadBlue

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatDetailScreen(
    currentUserId: String,
    chat: FirestoreChat?,
    messages: List<FirestoreMessage>,
    voicePlaybackState: VoicePlaybackState,
    isRecordingVoice: Boolean,
    recordingSeconds: Int,
    showBackButton: Boolean,
    onBack: () -> Unit,
    onSendText: (String) -> Unit,
    onSendImageOrVideo: (Uri, Boolean) -> Unit,
    onSendDocument: (Uri) -> Unit,
    onStartVoiceRecording: () -> Unit,
    onStopAndSendVoice: () -> Unit,
    onCancelVoiceRecording: () -> Unit,
    onToggleVoicePlay: (String, String?) -> Unit,
    onStartVoiceCall: () -> Unit,
    onStartVideoCall: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (showBackButton) {
        BackHandler(onBack = onBack)
    }

    val context = LocalContext.current
    var textInput by remember { mutableStateOf("") }
    var showEmojiBar by remember { mutableStateOf(false) }
    var showAttachMenu by remember { mutableStateOf(false) }
    var previewMediaUri by remember { mutableStateOf<String?>(null) }

    val listState = rememberLazyListState()
    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) {
            listState.animateScrollToItem(messages.size - 1)
        }
    }

    val imagePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) onSendImageOrVideo(uri, false)
    }

    val videoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) onSendImageOrVideo(uri, true)
    }

    val documentPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) onSendDocument(uri)
    }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) onStartVoiceRecording()
    }

    if (chat == null) {
        Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text("Select a conversation to begin", color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        return
    }

    val title = chat.displayTitleFor(currentUserId)
    val subtitle = if (chat.groupChat) {
        chat.participantNames.values.joinToString(", ").ifBlank { "${chat.memberUids.size} members" }
    } else {
        "Real-time Cloud Sync"
    }

    Scaffold(
        modifier = modifier
            .fillMaxSize()
            .imePadding(),
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                ),
                navigationIcon = {
                    if (showBackButton) {
                        IconButton(onClick = onBack, modifier = Modifier.testTag("chat_back_button")) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                        }
                    }
                },
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        ConnectXAvatar(
                            name = title,
                            colorHex = 0xFF10B981L,
                            isGroup = chat.groupChat,
                            online = !chat.groupChat,
                            size = 40.dp
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Column {
                            Text(
                                text = title,
                                style = MaterialTheme.typography.titleMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = subtitle,
                                style = MaterialTheme.typography.labelSmall,
                                color = Emerald500,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                },
                actions = {
                    if (!chat.groupChat) {
                        IconButton(onClick = onStartVoiceCall, modifier = Modifier.testTag("chat_voice_call_btn")) {
                            Icon(Icons.Filled.Call, contentDescription = "Voice Call", tint = Emerald500)
                        }
                        IconButton(onClick = onStartVideoCall, modifier = Modifier.testTag("chat_video_call_btn")) {
                            Icon(Icons.Filled.Videocam, contentDescription = "Video Call", tint = Emerald500)
                        }
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            LazyColumn(
                state = listState,
                contentPadding = PaddingValues(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                items(messages, key = { it.id }) { msg ->
                    val isMe = msg.senderId == currentUserId
                    MessageBubble(
                        message = msg,
                        isMe = isMe,
                        showSenderName = chat.groupChat && !isMe,
                        playbackState = voicePlaybackState,
                        onTogglePlayVoice = { onToggleVoicePlay(msg.id, msg.mediaUrl) },
                        onOpenMedia = { previewMediaUri = msg.mediaUrl },
                        onOpenDocument = { uriStr ->
                            if (!uriStr.isNullOrBlank()) {
                                try {
                                    val viewIntent = Intent(Intent.ACTION_VIEW, Uri.parse(uriStr)).apply {
                                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                    }
                                    context.startActivity(viewIntent)
                                } catch (_: Exception) {
                                }
                            }
                        }
                    )
                }
            }

            AnimatedVisibility(visible = showEmojiBar) {
                val emojis = listOf("😀", "😂", "❤️", "👍", "🔥", "🎉", "🙏", "😎", "🥳", "📞", "⏰", "✅")
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                ) {
                    items(emojis) { emoji ->
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.surface,
                            modifier = Modifier
                                .size(40.dp)
                                .clickable { textInput += emoji }
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(emoji, style = MaterialTheme.typography.titleMedium)
                            }
                        }
                    }
                }
            }

            Surface(
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 4.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                if (isRecordingVoice) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        IconButton(onClick = onCancelVoiceRecording) {
                            Icon(Icons.Filled.Close, contentDescription = "Cancel voice note", tint = DangerRed)
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(10.dp)
                                    .clip(CircleShape)
                                    .background(DangerRed)
                            )
                            Text(
                                text = "Recording ${formatDuration(recordingSeconds)}",
                                style = MaterialTheme.typography.titleMedium,
                                color = DangerRed
                            )
                        }
                        IconButton(
                            onClick = onStopAndSendVoice,
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .background(Emerald500)
                                .testTag("send_voice_button")
                        ) {
                            Icon(Icons.Filled.Stop, contentDescription = "Send voice message", tint = Navy950)
                        }
                    }
                } else {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(onClick = { showEmojiBar = !showEmojiBar }) {
                            Icon(
                                Icons.Filled.EmojiEmotions,
                                contentDescription = "Emoji picker",
                                tint = if (showEmojiBar) Emerald500 else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        Box {
                            IconButton(onClick = { showAttachMenu = true }) {
                                Icon(Icons.Filled.AttachFile, contentDescription = "Attach media or document")
                            }
                            DropdownMenu(
                                expanded = showAttachMenu,
                                onDismissRequest = { showAttachMenu = false }
                            ) {
                                DropdownMenuItem(
                                    leadingIcon = { Icon(Icons.Filled.Image, contentDescription = null, tint = Emerald500) },
                                    text = { Text("Photo (Gallery)") },
                                    onClick = {
                                        showAttachMenu = false
                                        imagePicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                                    }
                                )
                                DropdownMenuItem(
                                    leadingIcon = { Icon(Icons.Filled.VideoFile, contentDescription = null, tint = Emerald500) },
                                    text = { Text("Video") },
                                    onClick = {
                                        showAttachMenu = false
                                        videoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly))
                                    }
                                )
                                DropdownMenuItem(
                                    leadingIcon = { Icon(Icons.Filled.Description, contentDescription = null, tint = Emerald500) },
                                    text = { Text("Document") },
                                    onClick = {
                                        showAttachMenu = false
                                        documentPicker.launch(arrayOf("*/*"))
                                    }
                                )
                            }
                        }

                        OutlinedTextField(
                            value = textInput,
                            onValueChange = { textInput = it },
                            placeholder = { Text("Message...") },
                            maxLines = 4,
                            shape = RoundedCornerShape(24.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("chat_message_input")
                        )

                        Spacer(modifier = Modifier.width(6.dp))

                        if (textInput.isBlank()) {
                            IconButton(
                                onClick = {
                                    val granted = ContextCompat.checkSelfPermission(
                                        context, Manifest.permission.RECORD_AUDIO
                                    ) == PackageManager.PERMISSION_GRANTED
                                    if (granted) onStartVoiceRecording()
                                    else micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                },
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(CircleShape)
                                    .background(Emerald500)
                                    .testTag("record_voice_button")
                            ) {
                                Icon(Icons.Filled.Mic, contentDescription = "Record voice message", tint = Navy950)
                            }
                        } else {
                            IconButton(
                                onClick = {
                                    onSendText(textInput)
                                    textInput = ""
                                    showEmojiBar = false
                                },
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(CircleShape)
                                    .background(Emerald500)
                                    .testTag("send_message_button")
                            ) {
                                Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Send message", tint = Navy950)
                            }
                        }
                    }
                }
            }
        }
    }

    if (previewMediaUri != null) {
        Dialog(onDismissRequest = { previewMediaUri = null }) {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = Navy950
            ) {
                AsyncImage(
                    model = Uri.parse(previewMediaUri),
                    contentDescription = "Media preview",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(380.dp)
                )
            }
        }
    }
}

@Composable
private fun MessageBubble(
    message: FirestoreMessage,
    isMe: Boolean,
    showSenderName: Boolean,
    playbackState: VoicePlaybackState,
    onTogglePlayVoice: () -> Unit,
    onOpenMedia: () -> Unit,
    onOpenDocument: (String?) -> Unit
) {
    val msgType = enumValues<MessageType>().firstOrNull { it.name == message.type } ?: MessageType.TEXT
    val msgStatus = enumValues<MessageStatus>().firstOrNull { it.name == message.status } ?: MessageStatus.SENT
    val timeMillis = message.createdAt?.toDate()?.time ?: System.currentTimeMillis()

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (isMe) Arrangement.End else Arrangement.Start
    ) {
        Surface(
            shape = RoundedCornerShape(
                topStart = 18.dp,
                topEnd = 18.dp,
                bottomStart = if (isMe) 18.dp else 4.dp,
                bottomEnd = if (isMe) 4.dp else 18.dp
            ),
            color = if (isMe) Emerald900 else Navy800,
            modifier = Modifier.widthIn(max = 290.dp)
        ) {
            Column(modifier = Modifier.padding(10.dp)) {
                if (showSenderName) {
                    Text(
                        text = message.senderName,
                        style = MaterialTheme.typography.labelSmall,
                        color = Emerald500,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                }

                when (msgType) {
                    MessageType.IMAGE, MessageType.VIDEO -> {
                        if (!message.mediaUrl.isNullOrBlank()) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(170.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable(onClick = onOpenMedia)
                            ) {
                                AsyncImage(
                                    model = Uri.parse(message.mediaUrl),
                                    contentDescription = message.textContent,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                                if (msgType == MessageType.VIDEO) {
                                    Surface(
                                        shape = CircleShape,
                                        color = Navy950.copy(alpha = 0.72f),
                                        modifier = Modifier
                                            .size(44.dp)
                                            .align(Alignment.Center)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(Icons.Filled.PlayArrow, contentDescription = "Video", tint = Color.White)
                                        }
                                    }
                                }
                            }
                            Spacer(modifier = Modifier.height(4.dp))
                        }
                        Text(
                            text = message.fileName ?: message.textContent,
                            color = Color.White,
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }

                    MessageType.DOCUMENT -> {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .background(Color.White.copy(alpha = 0.08f))
                                .clickable { onOpenDocument(message.mediaUrl) }
                                .padding(10.dp)
                        ) {
                            Icon(Icons.Filled.Description, contentDescription = "Document", tint = Emerald500)
                            Spacer(modifier = Modifier.width(8.dp))
                            Column {
                                Text(
                                    text = message.fileName ?: "Document",
                                    color = Color.White,
                                    style = MaterialTheme.typography.bodyMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (message.fileSizeBytes > 0) {
                                    Text(
                                        text = "${(message.fileSizeBytes / 1024L).coerceAtLeast(1)} KB",
                                        color = Color.White.copy(alpha = 0.7f),
                                        style = MaterialTheme.typography.labelSmall
                                    )
                                }
                            }
                        }
                    }

                    MessageType.VOICE -> {
                        val isPlaying = playbackState.playingMessageId == message.id
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.width(210.dp)
                        ) {
                            IconButton(onClick = onTogglePlayVoice) {
                                Icon(
                                    imageVector = if (isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                                    contentDescription = if (isPlaying) "Pause voice" else "Play voice",
                                    tint = Emerald500
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                LinearProgressIndicator(
                                    progress = { if (isPlaying) playbackState.progress else 0f },
                                    color = Emerald500,
                                    trackColor = Color.White.copy(alpha = 0.24f),
                                    modifier = Modifier.fillMaxWidth()
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = formatDuration(message.voiceDurationSec.toInt()),
                                    color = Color.White.copy(alpha = 0.8f),
                                    style = MaterialTheme.typography.labelSmall
                                )
                            }
                        }
                    }

                    MessageType.TEXT -> {
                        Text(
                            text = message.textContent,
                            color = Color.White,
                            style = MaterialTheme.typography.bodyLarge
                        )
                    }
                }

                Spacer(modifier = Modifier.height(3.dp))
                Row(
                    modifier = Modifier.align(Alignment.End),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = formatTimeShort(timeMillis),
                        color = Color.White.copy(alpha = 0.65f),
                        style = MaterialTheme.typography.labelSmall
                    )
                    if (isMe) {
                        val (icon, tint) = when (msgStatus) {
                            MessageStatus.SENT -> Icons.Filled.Done to Color.White.copy(alpha = 0.65f)
                            MessageStatus.DELIVERED -> Icons.Filled.DoneAll to Color.White.copy(alpha = 0.65f)
                            MessageStatus.READ -> Icons.Filled.DoneAll to ReadBlue
                        }
                        Icon(
                            imageVector = icon,
                            contentDescription = msgStatus.name,
                            tint = tint,
                            modifier = Modifier.size(15.dp)
                        )
                    }
                }
            }
        }
    }
}
