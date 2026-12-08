package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.CallMade
import androidx.compose.material.icons.automirrored.filled.CallMissed
import androidx.compose.material.icons.automirrored.filled.CallReceived
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.automirrored.filled.PhoneCallback
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.firebase.FirestoreCallLog
import com.example.data.firebase.FirestoreContact
import com.example.data.firebase.UiState
import com.example.data.local.CallDirection
import com.example.ui.components.ConnectXAvatar
import com.example.ui.components.FirestoreErrorBanner
import com.example.ui.components.FirestoreLoadingState
import com.example.ui.components.formatDuration
import com.example.ui.components.formatTimeShort
import com.example.ui.theme.DangerRed
import com.example.ui.theme.Emerald500
import com.example.ui.theme.Navy950

@Composable
fun CallsScreen(
    callLogsState: UiState<List<FirestoreCallLog>>,
    contactsState: UiState<List<FirestoreContact>>,
    onStartVoiceCall: (FirestoreContact) -> Unit,
    onStartVideoCall: (FirestoreContact) -> Unit,
    onCallbackLog: (FirestoreCallLog, Boolean) -> Unit,
    onClearHistory: () -> Unit,
    onOpenContacts: () -> Unit,
    modifier: Modifier = Modifier
) {
    var showCallPicker by remember { mutableStateOf(false) }

    val callLogs = (callLogsState as? UiState.Success)?.data ?: emptyList()
    val contacts = (contactsState as? UiState.Success)?.data ?: emptyList()

    Column(modifier = modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text("Calls", style = MaterialTheme.typography.headlineMedium)
                Text(
                    text = "WebRTC Voice & Video History",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (callLogs.isNotEmpty()) {
                    IconButton(
                        onClick = onClearHistory,
                        modifier = Modifier.testTag("clear_calls_button")
                    ) {
                        Icon(Icons.Filled.DeleteSweep, contentDescription = "Clear call history")
                    }
                }
                Button(
                    onClick = { showCallPicker = true },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Emerald500,
                        contentColor = Navy950
                    ),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.testTag("new_call_button")
                ) {
                    Icon(Icons.Filled.Call, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Call", fontWeight = FontWeight.Bold)
                }
            }
        }

        when (callLogsState) {
            is UiState.Loading -> FirestoreLoadingState("Loading call history...")
            is UiState.Error -> FirestoreErrorBanner(callLogsState.message)
            is UiState.Success -> {
                if (callLogs.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(28.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(24.dp),
                                color = Emerald500.copy(alpha = 0.14f),
                                modifier = Modifier.size(72.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.PhoneCallback,
                                        contentDescription = null,
                                        tint = Emerald500,
                                        modifier = Modifier.size(34.dp)
                                    )
                                }
                            }
                            Text("No recent calls", style = MaterialTheme.typography.titleLarge)
                            Text(
                                text = "Place a live WebRTC voice or video call to any ConnectX contact on another device.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                OutlinedButton(onClick = onOpenContacts) {
                                    Text("Browse Contacts")
                                }
                                if (contacts.isNotEmpty()) {
                                    Button(
                                        onClick = { showCallPicker = true },
                                        colors = ButtonDefaults.buttonColors(containerColor = Emerald500, contentColor = Navy950)
                                    ) {
                                        Text("Start Call")
                                    }
                                }
                            }
                        }
                    }
                } else {
                    LazyColumn(
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        items(callLogs, key = { it.id }) { log ->
                            val direction = enumValues<CallDirection>().firstOrNull { it.name == log.direction } ?: CallDirection.OUTGOING
                            val timeMillis = log.createdAt?.toDate()?.time ?: System.currentTimeMillis()
                            Card(
                                shape = RoundedCornerShape(18.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(14.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    ConnectXAvatar(
                                        name = log.contactName,
                                        colorHex = 0xFF10B981,
                                        size = 46.dp
                                    )
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = log.contactName,
                                            style = MaterialTheme.typography.titleMedium,
                                            color = if (direction == CallDirection.MISSED) DangerRed else MaterialTheme.colorScheme.onSurface
                                        )
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            val dirIcon = when (direction) {
                                                CallDirection.OUTGOING -> Icons.AutoMirrored.Filled.CallMade
                                                CallDirection.INCOMING -> Icons.AutoMirrored.Filled.CallReceived
                                                CallDirection.MISSED -> Icons.AutoMirrored.Filled.CallMissed
                                            }
                                            Icon(
                                                imageVector = dirIcon,
                                                contentDescription = direction.name,
                                                tint = if (direction == CallDirection.MISSED) DangerRed else Emerald500,
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Text(
                                                text = buildString {
                                                    append(if (log.videoCall) "Video" else "Voice")
                                                    append(" • ")
                                                    append(formatTimeShort(timeMillis))
                                                    if (log.durationSec > 0) {
                                                        append(" (${formatDuration(log.durationSec.toInt())})")
                                                    }
                                                },
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                    if (log.contactId.isNotBlank()) {
                                        IconButton(onClick = { onCallbackLog(log, false) }) {
                                            Icon(Icons.Filled.Call, contentDescription = "Voice callback", tint = Emerald500)
                                        }
                                        IconButton(onClick = { onCallbackLog(log, true) }) {
                                            Icon(Icons.Filled.Videocam, contentDescription = "Video callback", tint = Emerald500)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCallPicker) {
        AlertDialog(
            onDismissRequest = { showCallPicker = false },
            title = { Text("Start WebRTC Call") },
            text = {
                if (contacts.isEmpty()) {
                    Text("Add a friend first using their ConnectX Code in the Contacts tab to start a voice or video call.")
                } else {
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.height(260.dp)
                    ) {
                        items(contacts, key = { it.uid }) { contact ->
                            Card(
                                shape = RoundedCornerShape(14.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    ConnectXAvatar(name = contact.displayName, colorHex = contact.avatarColorHex, size = 38.dp)
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(contact.displayName, style = MaterialTheme.typography.titleSmall)
                                        Text(contact.connectCode, style = MaterialTheme.typography.bodySmall)
                                    }
                                    IconButton(onClick = {
                                        showCallPicker = false
                                        onStartVoiceCall(contact)
                                    }) {
                                        Icon(Icons.Filled.Call, contentDescription = "Voice call", tint = Emerald500)
                                    }
                                    IconButton(onClick = {
                                        showCallPicker = false
                                        onStartVideoCall(contact)
                                    }) {
                                        Icon(Icons.Filled.Videocam, contentDescription = "Video call", tint = Emerald500)
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showCallPicker = false }) {
                    Text("Close")
                }
            }
        )
    }
}
