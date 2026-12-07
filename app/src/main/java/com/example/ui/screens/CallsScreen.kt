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
import androidx.compose.material.icons.filled.PhoneCallback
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
import com.example.data.local.CallDirection
import com.example.data.local.CallLogEntity
import com.example.data.local.ContactEntity
import com.example.ui.components.ConnectXAvatar
import com.example.ui.components.formatDuration
import com.example.ui.components.formatTimeShort
import com.example.ui.theme.DangerRed
import com.example.ui.theme.Emerald500
import com.example.ui.theme.Navy950

@Composable
fun CallsScreen(
    callLogs: List<CallLogEntity>,
    contacts: List<ContactEntity>,
    onStartVoiceCall: (ContactEntity) -> Unit,
    onStartVideoCall: (ContactEntity) -> Unit,
    onTestIncomingCall: (ContactEntity, Boolean) -> Unit,
    onCallbackLog: (CallLogEntity, Boolean) -> Unit,
    onClearHistory: () -> Unit,
    onOpenContacts: () -> Unit,
    modifier: Modifier = Modifier
) {
    var showCallPicker by remember { mutableStateOf(false) }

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
                    text = "HD Voice & Video History",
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
                                imageVector = Icons.Filled.PhoneCallback,
                                contentDescription = null,
                                tint = Emerald500,
                                modifier = Modifier.size(34.dp)
                            )
                        }
                    }
                    Text("No recent calls", style = MaterialTheme.typography.titleLarge)
                    Text(
                        text = "Start a voice or video call from your contacts, or test an incoming call screen.",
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
                                    color = if (log.direction == CallDirection.MISSED) DangerRed else MaterialTheme.colorScheme.onSurface
                                )
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    val dirIcon = when (log.direction) {
                                        CallDirection.OUTGOING -> Icons.AutoMirrored.Filled.CallMade
                                        CallDirection.INCOMING -> Icons.AutoMirrored.Filled.CallReceived
                                        CallDirection.MISSED -> Icons.AutoMirrored.Filled.CallMissed
                                    }
                                    Icon(
                                        imageVector = dirIcon,
                                        contentDescription = log.direction.name,
                                        tint = if (log.direction == CallDirection.MISSED) DangerRed else Emerald500,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = buildString {
                                            append(if (log.isVideo) "Video" else "Voice")
                                            append(" • ")
                                            append(formatTimeShort(log.timestampMillis))
                                            if (log.durationSec > 0) {
                                                append(" (${formatDuration(log.durationSec)})")
                                            }
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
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

    if (showCallPicker) {
        AlertDialog(
            onDismissRequest = { showCallPicker = false },
            title = { Text("Start or Test Call") },
            text = {
                if (contacts.isEmpty()) {
                    Text("Add a contact first in the Contacts tab to start a voice or video call.")
                } else {
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.height(260.dp)
                    ) {
                        items(contacts, key = { it.id }) { contact ->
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
                                    ConnectXAvatar(name = contact.name, colorHex = contact.avatarColorHex, size = 38.dp)
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(contact.name, style = MaterialTheme.typography.titleSmall)
                                        Text(contact.phone, style = MaterialTheme.typography.bodySmall)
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
                                    TextButton(onClick = {
                                        showCallPicker = false
                                        onTestIncomingCall(contact, false)
                                    }) {
                                        Text("Ring", style = MaterialTheme.typography.labelSmall)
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
