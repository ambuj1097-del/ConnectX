package com.example.ui.screens

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.filled.AddComment
import androidx.compose.material.icons.filled.GroupAdd
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.firebase.FirestoreChat
import com.example.data.firebase.FirestoreContact
import com.example.data.firebase.UiState
import com.example.data.local.SmartAlarmEntity
import com.example.ui.components.ConnectXAvatar
import com.example.ui.components.FirestoreErrorBanner
import com.example.ui.components.FirestoreLoadingState
import com.example.ui.components.UpcomingAlarmsHomeCard
import com.example.ui.components.formatTimeShort
import com.example.ui.theme.Emerald500
import com.example.ui.theme.Navy950

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ChatsScreen(
    currentUserId: String,
    chatsState: UiState<List<FirestoreChat>>,
    contactsState: UiState<List<FirestoreContact>>,
    enabledAlarms: List<SmartAlarmEntity>,
    selectedChatId: String?,
    onSelectChat: (String) -> Unit,
    onStartChatWithContact: (FirestoreContact) -> Unit,
    onCreateGroup: (String, List<FirestoreContact>) -> Unit,
    onDeleteChat: (String) -> Unit,
    onOpenAlarms: () -> Unit,
    onToggleAlarm: (SmartAlarmEntity, Boolean) -> Unit,
    onOpenContacts: () -> Unit,
    modifier: Modifier = Modifier
) {
    var searchQuery by remember { mutableStateOf("") }
    var showNewChatDialog by remember { mutableStateOf(false) }
    var showNewGroupDialog by remember { mutableStateOf(false) }

    val chats = (chatsState as? UiState.Success)?.data ?: emptyList()
    val contacts = (contactsState as? UiState.Success)?.data ?: emptyList()

    val filteredChats = remember(chats, searchQuery, currentUserId) {
        if (searchQuery.isBlank()) chats
        else chats.filter {
            it.displayTitleFor(currentUserId).contains(searchQuery, ignoreCase = true) ||
                it.lastMessagePreview.contains(searchQuery, ignoreCase = true)
        }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        floatingActionButton = {
            FloatingActionButton(
                onClick = { showNewChatDialog = true },
                containerColor = Emerald500,
                contentColor = Navy950,
                modifier = Modifier.testTag("new_chat_fab")
            ) {
                Icon(Icons.Filled.AddComment, contentDescription = "New Chat")
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 14.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("ConnectX", style = MaterialTheme.typography.headlineMedium)
                IconButton(
                    onClick = { showNewGroupDialog = true },
                    modifier = Modifier.testTag("create_group_button")
                ) {
                    Icon(Icons.Filled.GroupAdd, contentDescription = "Create Group Chat")
                }
            }

            Column(modifier = Modifier.padding(horizontal = 16.dp)) {
                UpcomingAlarmsHomeCard(
                    enabledAlarms = enabledAlarms,
                    onOpenAlarms = onOpenAlarms,
                    onToggleAlarm = onToggleAlarm
                )
                Spacer(modifier = Modifier.height(12.dp))
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("Search chats & groups...") },
                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("chats_search_input")
                )
                Spacer(modifier = Modifier.height(10.dp))
            }

            when (chatsState) {
                is UiState.Loading -> FirestoreLoadingState("Syncing real-time chats...")
                is UiState.Error -> FirestoreErrorBanner(chatsState.message)
                is UiState.Success -> {
                    if (filteredChats.isEmpty()) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(24.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Image(
                                    painter = painterResource(id = R.drawable.img_empty_state),
                                    contentDescription = "No conversations yet",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .size(132.dp)
                                        .clip(CircleShape)
                                )
                                Text("No conversations yet", style = MaterialTheme.typography.titleLarge)
                                Text(
                                    text = "Add a friend using their ConnectX Code in Contacts, then start a real-time 1-to-1 chat or group.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    if (contacts.isNotEmpty()) {
                                        Button(
                                            onClick = { showNewChatDialog = true },
                                            colors = ButtonDefaults.buttonColors(containerColor = Emerald500, contentColor = Navy950)
                                        ) {
                                            Text("Start Chat")
                                        }
                                    } else {
                                        OutlinedButton(onClick = onOpenContacts) {
                                            Text("Add Friend")
                                        }
                                    }
                                }
                            }
                        }
                    } else {
                        LazyColumn(
                            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 88.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            items(filteredChats, key = { it.id }) { chat ->
                                var menuExpanded by remember { mutableStateOf(false) }
                                val isSelected = chat.id == selectedChatId
                                val title = chat.displayTitleFor(currentUserId)
                                val timeMillis = (chat.updatedAt ?: chat.createdAt)?.toDate()?.time ?: System.currentTimeMillis()
                                val colorPalette = listOf(0xFF10B981L, 0xFF0EA5E9L, 0xFF8B5CF6L, 0xFFF59E0BL, 0xFF14B8A6L)
                                val avatarColor = colorPalette[(chat.id.hashCode() and 0x7fffffff) % colorPalette.size]

                                Card(
                                    shape = RoundedCornerShape(18.dp),
                                    colors = CardDefaults.cardColors(
                                        containerColor = if (isSelected) {
                                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                                        } else {
                                            MaterialTheme.colorScheme.surface
                                        }
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .combinedClickable(
                                            onClick = { onSelectChat(chat.id) },
                                            onLongClick = {
                                                if (chat.createdBy == currentUserId) {
                                                    menuExpanded = true
                                                }
                                            }
                                        )
                                        .testTag("chat_card_${chat.id}")
                                ) {
                                    Box {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(14.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            ConnectXAvatar(
                                                name = title,
                                                colorHex = avatarColor,
                                                isGroup = chat.groupChat,
                                                online = !chat.groupChat,
                                                size = 50.dp
                                            )
                                            Spacer(modifier = Modifier.width(12.dp))
                                            Column(modifier = Modifier.weight(1f)) {
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    horizontalArrangement = Arrangement.SpaceBetween,
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Text(
                                                        text = title,
                                                        style = MaterialTheme.typography.titleMedium,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis,
                                                        modifier = Modifier.weight(1f)
                                                    )
                                                    Text(
                                                        text = formatTimeShort(timeMillis),
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                                    )
                                                }
                                                Spacer(modifier = Modifier.height(4.dp))
                                                Text(
                                                    text = chat.lastMessagePreview.ifBlank { "Tap to message" },
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        }

                                        if (chat.createdBy == currentUserId) {
                                            DropdownMenu(
                                                expanded = menuExpanded,
                                                onDismissRequest = { menuExpanded = false }
                                            ) {
                                                DropdownMenuItem(
                                                    text = { Text("Delete chat") },
                                                    onClick = {
                                                        menuExpanded = false
                                                        onDeleteChat(chat.id)
                                                    }
                                                )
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
    }

    if (showNewChatDialog) {
        AlertDialog(
            onDismissRequest = { showNewChatDialog = false },
            title = { Text("Start New Chat") },
            text = {
                if (contacts.isEmpty()) {
                    Text("No contacts yet. Add a friend using their ConnectX Code in the Contacts tab first.")
                } else {
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.height(260.dp)
                    ) {
                        items(contacts, key = { it.uid }) { contact ->
                            Card(
                                onClick = {
                                    showNewChatDialog = false
                                    onStartChatWithContact(contact)
                                },
                                shape = RoundedCornerShape(14.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    ConnectXAvatar(name = contact.displayName, colorHex = contact.avatarColorHex, size = 38.dp)
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(contact.displayName, style = MaterialTheme.typography.titleSmall)
                                        Text(contact.connectCode, style = MaterialTheme.typography.bodySmall)
                                    }
                                    Icon(Icons.AutoMirrored.Filled.Chat, contentDescription = null, tint = Emerald500)
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showNewChatDialog = false }) { Text("Close") }
            }
        )
    }

    if (showNewGroupDialog) {
        var groupName by remember { mutableStateOf("") }
        val selected = remember { mutableStateListOf<FirestoreContact>() }
        AlertDialog(
            onDismissRequest = { showNewGroupDialog = false },
            title = { Text("Create Group Chat") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = groupName,
                        onValueChange = { groupName = it },
                        label = { Text("Group Name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (contacts.isEmpty()) {
                        Text("Add friends first to add members to a group.")
                    } else {
                        LazyColumn(modifier = Modifier.height(200.dp)) {
                            items(contacts, key = { it.uid }) { contact ->
                                val isChecked = selected.any { it.uid == contact.uid }
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Checkbox(
                                        checked = isChecked,
                                        onCheckedChange = { checked ->
                                            if (checked) selected.add(contact) else selected.removeAll { it.uid == contact.uid }
                                        }
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(contact.displayName, style = MaterialTheme.typography.bodyMedium)
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    enabled = groupName.isNotBlank() && selected.isNotEmpty(),
                    onClick = {
                        onCreateGroup(groupName, selected.toList())
                        showNewGroupDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Emerald500, contentColor = Navy950)
                ) {
                    Text("Create")
                }
            },
            dismissButton = {
                TextButton(onClick = { showNewGroupDialog = false }) { Text("Cancel") }
            }
        )
    }
}
