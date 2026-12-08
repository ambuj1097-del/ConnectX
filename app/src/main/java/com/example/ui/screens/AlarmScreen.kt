package com.example.ui.screens

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddAlarm
import androidx.compose.material.icons.filled.Alarm
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.alarm.AlarmSoundOption
import com.example.alarm.SmartAlarmScheduler
import com.example.data.firebase.FirestoreContact
import com.example.data.local.AlarmCategory
import com.example.data.local.SmartAlarmEntity
import com.example.ui.theme.AmberGold
import com.example.ui.theme.Emerald500
import com.example.ui.theme.Navy950

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AlarmScreen(
    alarms: List<SmartAlarmEntity>,
    contacts: List<FirestoreContact>,
    preselectedContactForReminder: FirestoreContact?,
    onClearPreselectedContact: () -> Unit,
    getAlarmSounds: () -> List<AlarmSoundOption>,
    onPreviewSound: (String) -> Unit,
    onStopPreview: () -> Unit,
    onSaveAlarm: (
        existingId: Long,
        title: String,
        hour: Int,
        minute: Int,
        repeatMask: Int,
        soundUri: String,
        soundTitle: String,
        category: AlarmCategory,
        linkedContact: FirestoreContact?,
        taskNote: String,
        snoozeMinutes: Int
    ) -> Unit,
    onToggleAlarm: (SmartAlarmEntity, Boolean) -> Unit,
    onTestAlarm5Sec: (SmartAlarmEntity) -> Unit,
    onDeleteAlarm: (SmartAlarmEntity) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var editingAlarm by remember { mutableStateOf<SmartAlarmEntity?>(null) }
    var showEditor by remember { mutableStateOf(false) }

    LaunchedEffect(preselectedContactForReminder) {
        if (preselectedContactForReminder != null) {
            editingAlarm = null
            showEditor = true
        }
    }

    var hasNotifPerm by remember {
        mutableStateOf(
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
            } else true
        )
    }

    val notifLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted -> hasNotifPerm = granted }

    val canExactAlarm = SmartAlarmScheduler.canScheduleExactAlarms(context)

    Scaffold(
        modifier = modifier.fillMaxSize(),
        floatingActionButton = {
            FloatingActionButton(
                onClick = {
                    editingAlarm = null
                    showEditor = true
                },
                containerColor = Emerald500,
                contentColor = Navy950,
                modifier = Modifier.testTag("add_alarm_fab")
            ) {
                Icon(Icons.Filled.AddAlarm, contentDescription = "Create Smart Alarm")
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 14.dp)) {
                Text("Smart Alarm", style = MaterialTheme.typography.headlineMedium)
                Text(
                    text = "Native alarms, call & chat reminders, and personal tasks",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (!hasNotifPerm || !canExactAlarm) {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = AmberGold.copy(alpha = 0.14f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "Enable permissions for reliable ringing & notifications",
                            style = MaterialTheme.typography.labelLarge
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (!hasNotifPerm && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                OutlinedButton(onClick = { notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) }) {
                                    Text("Allow Notifications")
                                }
                            }
                            if (!canExactAlarm && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                                OutlinedButton(onClick = {
                                    val intent = Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM).apply {
                                        data = Uri.parse("package:${context.packageName}")
                                    }
                                    context.startActivity(intent)
                                }) {
                                    Text("Exact Alarm Access")
                                }
                            }
                        }
                    }
                }
            }

            if (alarms.isEmpty()) {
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
                                Icon(Icons.Filled.Alarm, contentDescription = null, tint = Emerald500, modifier = Modifier.size(36.dp))
                            }
                        }
                        Text("No alarms scheduled", style = MaterialTheme.typography.titleLarge)
                        Text(
                            text = "Set wake-up alarms, call reminders, message reminders, or personal task alerts.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Button(
                            onClick = { showEditor = true },
                            colors = ButtonDefaults.buttonColors(containerColor = Emerald500, contentColor = Navy950)
                        ) {
                            Text("Create Smart Alarm")
                        }
                    }
                }
            } else {
                LazyColumn(
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 88.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    items(alarms, key = { it.id }) { alarm ->
                        Card(
                            shape = RoundedCornerShape(20.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    editingAlarm = alarm
                                    showEditor = true
                                }
                                .testTag("alarm_card_${alarm.id}")
                        ) {
                            Column(modifier = Modifier.padding(16.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Text(
                                                text = String.format("%02d:%02d", alarm.hour, alarm.minute),
                                                style = MaterialTheme.typography.displayLarge,
                                                color = if (alarm.enabled) Emerald500 else MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                            Surface(
                                                shape = RoundedCornerShape(50),
                                                color = Emerald500.copy(alpha = 0.14f)
                                            ) {
                                                Text(
                                                    text = alarm.category.label,
                                                    color = Emerald500,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                                )
                                            }
                                        }
                                        Text(alarm.title, style = MaterialTheme.typography.titleMedium)
                                        if (!alarm.linkedContactName.isNullOrBlank()) {
                                            Text(
                                                text = "Linked Contact: ${alarm.linkedContactName}",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = Emerald500
                                            )
                                        }
                                        if (alarm.taskNote.isNotBlank()) {
                                            Text(
                                                text = alarm.taskNote,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                    Switch(
                                        checked = alarm.enabled,
                                        onCheckedChange = { onToggleAlarm(alarm, it) },
                                        colors = SwitchDefaults.colors(
                                            checkedThumbColor = Navy950,
                                            checkedTrackColor = Emerald500
                                        ),
                                        modifier = Modifier.testTag("alarm_switch_${alarm.id}")
                                    )
                                }
                                Spacer(modifier = Modifier.height(10.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "${SmartAlarmScheduler.formatRepeatDays(alarm.repeatDaysMask)} • ${alarm.soundTitle} • Snooze ${alarm.snoozeMinutes}m",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Row {
                                        TextButton(
                                            onClick = { onTestAlarm5Sec(alarm) },
                                            modifier = Modifier.testTag("alarm_test_btn_${alarm.id}")
                                        ) {
                                            Icon(Icons.Filled.NotificationsActive, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text("Test 5s")
                                        }
                                        IconButton(onClick = { onDeleteAlarm(alarm) }) {
                                            Icon(Icons.Filled.DeleteOutline, contentDescription = "Delete alarm")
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

    if (showEditor) {
        AlarmEditorDialog(
            initialAlarm = editingAlarm,
            contacts = contacts,
            preselectedContact = preselectedContactForReminder,
            sounds = remember { getAlarmSounds() },
            onPreviewSound = onPreviewSound,
            onStopPreview = onStopPreview,
            onDismiss = {
                onStopPreview()
                onClearPreselectedContact()
                showEditor = false
            },
            onSave = { title, hour, minute, mask, soundUri, soundTitle, category, contact, note, snooze ->
                onStopPreview()
                onClearPreselectedContact()
                onSaveAlarm(
                    editingAlarm?.id ?: 0L,
                    title, hour, minute, mask, soundUri, soundTitle, category, contact, note, snooze
                )
                showEditor = false
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun AlarmEditorDialog(
    initialAlarm: SmartAlarmEntity?,
    contacts: List<FirestoreContact>,
    preselectedContact: FirestoreContact?,
    sounds: List<AlarmSoundOption>,
    onPreviewSound: (String) -> Unit,
    onStopPreview: () -> Unit,
    onDismiss: () -> Unit,
    onSave: (
        title: String,
        hour: Int,
        minute: Int,
        mask: Int,
        soundUri: String,
        soundTitle: String,
        category: AlarmCategory,
        contact: FirestoreContact?,
        note: String,
        snooze: Int
    ) -> Unit
) {
    DisposableEffect(Unit) {
        onDispose { onStopPreview() }
    }

    val defaultCategory = when {
        initialAlarm != null -> initialAlarm.category
        preselectedContact != null -> AlarmCategory.CALL_FRIEND
        else -> AlarmCategory.GENERAL
    }
    var category by remember { mutableStateOf(defaultCategory) }
    var selectedContact by remember {
        mutableStateOf(
            preselectedContact ?: contacts.firstOrNull {
                !initialAlarm?.linkedContactPhone.isNullOrBlank() && it.uid == initialAlarm.linkedContactPhone
            }
        )
    }
    var title by remember {
        mutableStateOf(
            initialAlarm?.title ?: preselectedContact?.let { "Call ${it.displayName}" } ?: ""
        )
    }
    var taskNote by remember { mutableStateOf(initialAlarm?.taskNote ?: "") }
    var repeatMask by remember { mutableIntStateOf(initialAlarm?.repeatDaysMask ?: 0) }
    var selectedSound by remember {
        mutableStateOf(
            sounds.firstOrNull { it.uriString == initialAlarm?.soundUri } ?: sounds.first()
        )
    }
    var snoozeMinutes by remember { mutableIntStateOf(initialAlarm?.snoozeMinutes ?: 5) }

    val timeState = rememberTimePickerState(
        initialHour = initialAlarm?.hour ?: 8,
        initialMinute = initialAlarm?.minute ?: 0,
        is24Hour = true
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initialAlarm == null) "New Smart Alarm" else "Edit Smart Alarm") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    TimePicker(state = timeState)
                }

                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Alarm Name") },
                    placeholder = { Text("e.g. Morning Standup or Call Mom") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("alarm_title_input")
                )

                Text("Reminder Type", style = MaterialTheme.typography.labelLarge)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    AlarmCategory.entries.forEach { cat ->
                        FilterChip(
                            selected = category == cat,
                            onClick = { category = cat },
                            label = { Text(cat.label) }
                        )
                    }
                }

                if (category == AlarmCategory.CALL_FRIEND || category == AlarmCategory.MESSAGE_FRIEND) {
                    Text("Select Friend", style = MaterialTheme.typography.labelLarge)
                    if (contacts.isEmpty()) {
                        Text(
                            "Add contacts first to link a friend reminder.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            contacts.forEach { contact ->
                                FilterChip(
                                    selected = selectedContact?.uid == contact.uid,
                                    onClick = {
                                        selectedContact = contact
                                        if (title.isBlank() || title.startsWith("Call ") || title.startsWith("Message ")) {
                                            title = if (category == AlarmCategory.CALL_FRIEND) "Call ${contact.displayName}" else "Message ${contact.displayName}"
                                        }
                                    },
                                    label = { Text(contact.displayName) }
                                )
                            }
                        }
                    }
                }

                OutlinedTextField(
                    value = taskNote,
                    onValueChange = { taskNote = it },
                    label = { Text("Task / Reminder Note (optional)") },
                    maxLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )

                Text("Repeat Days", style = MaterialTheme.typography.labelLarge)
                val days = listOf("M", "T", "W", "T", "F", "S", "S")
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    days.forEachIndexed { idx, label ->
                        val checked = (repeatMask and (1 shl idx)) != 0
                        FilterChip(
                            selected = checked,
                            onClick = { repeatMask = repeatMask xor (1 shl idx) },
                            label = { Text(label) }
                        )
                    }
                }

                Text("Alarm Sound", style = MaterialTheme.typography.labelLarge)
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    sounds.take(5).forEach { sound ->
                        val isChosen = selectedSound.uriString == sound.uriString
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (isChosen) Emerald500.copy(alpha = 0.16f) else MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { selectedSound = sound }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Filled.MusicNote, contentDescription = null, tint = Emerald500, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(sound.title, style = MaterialTheme.typography.bodyMedium)
                                }
                                IconButton(
                                    onClick = { onPreviewSound(sound.uriString) },
                                    modifier = Modifier.size(32.dp)
                                ) {
                                    Icon(Icons.Filled.PlayArrow, contentDescription = "Preview sound", tint = Emerald500)
                                }
                            }
                        }
                    }
                }

                Text("Snooze Duration", style = MaterialTheme.typography.labelLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(5, 10, 15).forEach { mins ->
                        FilterChip(
                            selected = snoozeMinutes == mins,
                            onClick = { snoozeMinutes = mins },
                            label = { Text("${mins}m") }
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSave(
                        title,
                        timeState.hour,
                        timeState.minute,
                        repeatMask,
                        selectedSound.uriString,
                        selectedSound.title,
                        category,
                        selectedContact,
                        taskNote,
                        snoozeMinutes
                    )
                },
                colors = ButtonDefaults.buttonColors(containerColor = Emerald500, contentColor = Navy950),
                modifier = Modifier.testTag("save_alarm_button")
            ) {
                Text("Save Alarm", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
