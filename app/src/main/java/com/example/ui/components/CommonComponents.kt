package com.example.ui.components

import android.net.Uri
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Alarm
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.alarm.SmartAlarmScheduler
import com.example.data.local.AlarmCategory
import com.example.data.local.SmartAlarmEntity
import com.example.ui.theme.Emerald400
import com.example.ui.theme.Emerald500
import com.example.ui.theme.Navy800
import com.example.ui.theme.Navy900
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun ConnectXAvatar(
    name: String,
    colorHex: Long,
    avatarUri: String? = null,
    isGroup: Boolean = false,
    online: Boolean = false,
    size: Dp = 48.dp,
    modifier: Modifier = Modifier
) {
    val baseColor = Color(colorHex)
    Box(modifier = modifier.size(size)) {
        if (!avatarUri.isNullOrBlank()) {
            AsyncImage(
                model = Uri.parse(avatarUri),
                contentDescription = "$name avatar",
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(size)
                    .clip(CircleShape)
            )
        } else {
            Box(
                modifier = Modifier
                    .size(size)
                    .clip(CircleShape)
                    .background(
                        Brush.linearGradient(
                            listOf(baseColor, baseColor.copy(alpha = 0.72f))
                        )
                    ),
                contentAlignment = Alignment.Center
            ) {
                if (isGroup) {
                    Icon(
                        imageVector = Icons.Filled.Group,
                        contentDescription = "$name group",
                        tint = Color.White,
                        modifier = Modifier.size(size * 0.52f)
                    )
                } else {
                    val initials = name.trim()
                        .split(" ")
                        .filter { it.isNotBlank() }
                        .take(2)
                        .joinToString("") { it.first().uppercase() }
                        .ifEmpty { "?" }
                    Text(
                        text = initials,
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        style = if (size >= 56.dp) MaterialTheme.typography.titleLarge else MaterialTheme.typography.titleMedium
                    )
                }
            }
        }
        if (online && !isGroup) {
            Box(
                modifier = Modifier
                    .size((size * 0.27f).coerceAtLeast(12.dp))
                    .align(Alignment.BottomEnd)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surface)
                    .padding(2.dp)
                    .clip(CircleShape)
                    .background(Emerald500)
            )
        }
    }
}

@Composable
fun UpcomingAlarmsHomeCard(
    enabledAlarms: List<SmartAlarmEntity>,
    onOpenAlarms: () -> Unit,
    onToggleAlarm: (SmartAlarmEntity, Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val nextAlarm = enabledAlarms.minByOrNull { it.nextTriggerMillis.takeIf { t -> t > 0 } ?: Long.MAX_VALUE }
    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
        ),
        modifier = modifier
            .fillMaxWidth()
            .animateContentSize()
            .clickable(onClick = onOpenAlarms)
            .testTag("home_upcoming_alarm_card")
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.horizontalGradient(
                        listOf(
                            Navy900.copy(alpha = 0.92f),
                            Navy800.copy(alpha = 0.88f)
                        )
                    )
                )
                .border(1.dp, Emerald500.copy(alpha = 0.28f), RoundedCornerShape(20.dp))
                .padding(16.dp)
        ) {
            if (nextAlarm == null) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Surface(
                            shape = CircleShape,
                            color = Emerald500.copy(alpha = 0.16f),
                            modifier = Modifier.size(42.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Filled.Alarm,
                                    contentDescription = "Smart Alarm",
                                    tint = Emerald400
                                )
                            }
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Text(
                                text = "Smart Alarm Ready",
                                style = MaterialTheme.typography.titleMedium,
                                color = Color.White
                            )
                            Text(
                                text = "Schedule call, chat, or wake-up reminders",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color.White.copy(alpha = 0.72f)
                            )
                        }
                    }
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = Emerald500
                    ) {
                        Text(
                            text = "Set",
                            color = Navy900,
                            style = MaterialTheme.typography.labelLarge,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                        )
                    }
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = Emerald500.copy(alpha = 0.18f),
                            modifier = Modifier.size(46.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                val icon = when (nextAlarm.category) {
                                    AlarmCategory.CALL_FRIEND -> Icons.Filled.Call
                                    AlarmCategory.MESSAGE_FRIEND -> Icons.AutoMirrored.Filled.Chat
                                    AlarmCategory.TASK -> Icons.Filled.CheckCircle
                                    AlarmCategory.GENERAL -> Icons.Filled.Alarm
                                }
                                Icon(
                                    imageVector = icon,
                                    contentDescription = nextAlarm.category.label,
                                    tint = Emerald400
                                )
                            }
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(
                                    text = String.format("%02d:%02d", nextAlarm.hour, nextAlarm.minute),
                                    style = MaterialTheme.typography.titleLarge,
                                    color = Emerald400,
                                    fontWeight = FontWeight.Bold
                                )
                                Surface(
                                    shape = RoundedCornerShape(50),
                                    color = Emerald500.copy(alpha = 0.16f)
                                ) {
                                    Text(
                                        text = nextAlarm.category.label,
                                        color = Emerald400,
                                        style = MaterialTheme.typography.labelSmall,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                    )
                                }
                            }
                            Text(
                                text = nextAlarm.title,
                                style = MaterialTheme.typography.bodyMedium,
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${SmartAlarmScheduler.formatRepeatDays(nextAlarm.repeatDaysMask)} • ${enabledAlarms.size} active",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color.White.copy(alpha = 0.68f)
                            )
                        }
                    }
                    Switch(
                        checked = nextAlarm.enabled,
                        onCheckedChange = { onToggleAlarm(nextAlarm, it) },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Navy900,
                            checkedTrackColor = Emerald500
                        ),
                        modifier = Modifier.testTag("home_alarm_toggle")
                    )
                }
            }
        }
    }
}

fun formatTimeShort(millis: Long): String {
    val sdf = SimpleDateFormat("HH:mm", Locale.getDefault())
    return sdf.format(Date(millis))
}

fun formatLastSeen(online: Boolean, lastSeenMillis: Long): String {
    if (online) return "Online"
    val sdf = SimpleDateFormat("MMM d, HH:mm", Locale.getDefault())
    return "Last seen ${sdf.format(Date(lastSeenMillis))}"
}

fun formatDuration(seconds: Int): String {
    val mins = seconds / 60
    val secs = seconds % 60
    return String.format("%02d:%02d", mins, secs)
}

@Composable
fun FirestoreLoadingState(label: String = "Syncing with ConnectX Cloud...") {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(32.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            androidx.compose.material3.CircularProgressIndicator(color = Emerald500)
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
fun FirestoreErrorBanner(message: String) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.errorContainer
        ),
        modifier = Modifier
            .fillMaxWidth()
            .padding(16.dp)
    ) {
        Text(
            text = message,
            color = MaterialTheme.colorScheme.onErrorContainer,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.padding(16.dp)
        )
    }
}
