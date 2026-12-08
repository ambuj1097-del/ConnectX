package com.example.alarm

import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.filled.AlarmOff
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Snooze
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.MainActivity
import com.example.data.local.AlarmCategory
import com.example.ui.theme.ConnectXTheme
import com.example.ui.theme.Emerald500
import com.example.ui.theme.Navy950
import com.example.ui.theme.Navy850

class AlarmRingingActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val alarmId = intent.getLongExtra(SmartAlarmScheduler.EXTRA_ALARM_ID, -1L)
        val title = intent.getStringExtra(SmartAlarmScheduler.EXTRA_ALARM_TITLE) ?: "Smart Alarm"
        val categoryName = intent.getStringExtra(SmartAlarmScheduler.EXTRA_ALARM_CATEGORY) ?: AlarmCategory.GENERAL.name
        val category = enumValues<AlarmCategory>().firstOrNull { it.name == categoryName } ?: AlarmCategory.GENERAL
        val soundUri = intent.getStringExtra(SmartAlarmScheduler.EXTRA_ALARM_SOUND_URI) ?: ""
        val note = intent.getStringExtra(SmartAlarmScheduler.EXTRA_ALARM_NOTE) ?: ""
        val contactId = intent.getLongExtra(SmartAlarmScheduler.EXTRA_CONTACT_ID, -1L)
        val contactName = intent.getStringExtra(SmartAlarmScheduler.EXTRA_CONTACT_NAME) ?: ""
        val contactPhone = intent.getStringExtra(SmartAlarmScheduler.EXTRA_CONTACT_PHONE) ?: ""
        val snoozeMinutes = intent.getIntExtra(SmartAlarmScheduler.EXTRA_SNOOZE_MINUTES, 5)
        val hour = intent.getIntExtra(SmartAlarmScheduler.EXTRA_HOUR, 7)
        val minute = intent.getIntExtra(SmartAlarmScheduler.EXTRA_MINUTE, 0)

        setContent {
            ConnectXTheme(darkTheme = true) {
                val infiniteTransition = rememberInfiniteTransition(label = "alarm_pulse")
                val pulseScale by infiniteTransition.animateFloat(
                    initialValue = 1f,
                    targetValue = 1.24f,
                    animationSpec = infiniteRepeatable(
                        animation = tween(900),
                        repeatMode = RepeatMode.Reverse
                    ),
                    label = "pulse"
                )

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                listOf(Navy950, Navy850, Color(0xFF062B24))
                            )
                        )
                        .safeDrawingPadding()
                        .padding(24.dp)
                ) {
                    Column(
                        modifier = Modifier.fillMaxSize(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Spacer(modifier = Modifier.height(24.dp))
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = Emerald500.copy(alpha = 0.18f)
                            ) {
                                Text(
                                    text = category.label.uppercase(),
                                    color = Emerald500,
                                    style = MaterialTheme.typography.labelLarge,
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
                                )
                            }
                            Spacer(modifier = Modifier.height(24.dp))
                            Text(
                                text = String.format("%02d:%02d", hour, minute),
                                fontSize = 68.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.White,
                                style = MaterialTheme.typography.displayLarge
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = title,
                                style = MaterialTheme.typography.headlineSmall,
                                color = Color.White,
                                textAlign = TextAlign.Center
                            )
                            if (contactName.isNotBlank()) {
                                Spacer(modifier = Modifier.height(8.dp))
                                Text(
                                    text = "Contact: $contactName",
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = Emerald500
                                )
                            }
                            if (note.isNotBlank()) {
                                Spacer(modifier = Modifier.height(8.dp))
                                Text(
                                    text = note,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = Color.White.copy(alpha = 0.78f),
                                    textAlign = TextAlign.Center
                                )
                            }
                        }

                        Box(contentAlignment = Alignment.Center) {
                            Box(
                                modifier = Modifier
                                    .size(150.dp)
                                    .scale(pulseScale)
                                    .background(Emerald500.copy(alpha = 0.2f), CircleShape)
                            )
                            Box(
                                modifier = Modifier
                                    .size(110.dp)
                                    .background(Emerald500, CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.NotificationsActive,
                                    contentDescription = "Alarm ringing",
                                    tint = Navy950,
                                    modifier = Modifier.size(48.dp)
                                )
                            }
                        }

                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            if ((category == AlarmCategory.CALL_FRIEND || category == AlarmCategory.MESSAGE_FRIEND) && (contactId > 0 || contactPhone.isNotBlank())) {
                                Button(
                                    onClick = {
                                        dismissAlarm(alarmId)
                                        val mainIntent = Intent(this@AlarmRingingActivity, MainActivity::class.java).apply {
                                            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                                            putExtra(AlarmReceiver.EXTRA_ACTION_TYPE, category.name)
                                            putExtra(SmartAlarmScheduler.EXTRA_CONTACT_ID, contactId)
                                            putExtra(SmartAlarmScheduler.EXTRA_CONTACT_PHONE, contactPhone)
                                            putExtra(SmartAlarmScheduler.EXTRA_CONTACT_NAME, contactName)
                                        }
                                        startActivity(mainIntent)
                                        finish()
                                    },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = Emerald500,
                                        contentColor = Navy950
                                    ),
                                    shape = RoundedCornerShape(16.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(56.dp)
                                        .testTag("alarm_ringing_quick_action")
                                ) {
                                    Icon(
                                        imageVector = if (category == AlarmCategory.CALL_FRIEND) Icons.Filled.Call else Icons.AutoMirrored.Filled.Chat,
                                        contentDescription = null
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = if (category == AlarmCategory.CALL_FRIEND) "Call $contactName Now" else "Message $contactName Now",
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                OutlinedButton(
                                    onClick = {
                                        AlarmAudioPlayer.stopRinging()
                                        (getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager).cancel(alarmId.toInt())
                                        SmartAlarmScheduler.scheduleSnooze(
                                            this@AlarmRingingActivity,
                                            alarmId, snoozeMinutes, title, categoryName, soundUri, note,
                                            contactId, contactName, contactPhone, hour, minute
                                        )
                                        finish()
                                    },
                                    shape = RoundedCornerShape(16.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(56.dp)
                                        .testTag("alarm_snooze_button")
                                ) {
                                    Icon(Icons.Filled.Snooze, contentDescription = null, tint = Color.White)
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text("Snooze ${snoozeMinutes}m", color = Color.White)
                                }

                                Button(
                                    onClick = {
                                        dismissAlarm(alarmId)
                                        finish()
                                    },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = Color(0xFFEF4444),
                                        contentColor = Color.White
                                    ),
                                    shape = RoundedCornerShape(16.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(56.dp)
                                        .testTag("alarm_dismiss_button")
                                ) {
                                    Icon(Icons.Filled.AlarmOff, contentDescription = null)
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text("Dismiss", fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    private fun dismissAlarm(alarmId: Long) {
        AlarmAudioPlayer.stopRinging()
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.cancel(alarmId.toInt())
    }
}
