package com.example.alarm

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import com.example.MainActivity
import com.example.R
import com.example.data.local.AlarmCategory
import com.example.data.local.ConnectXDatabase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class AlarmReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val alarmId = intent.getLongExtra(SmartAlarmScheduler.EXTRA_ALARM_ID, -1L)
        val title = intent.getStringExtra(SmartAlarmScheduler.EXTRA_ALARM_TITLE) ?: "ConnectX Smart Alarm"
        val categoryName = intent.getStringExtra(SmartAlarmScheduler.EXTRA_ALARM_CATEGORY) ?: AlarmCategory.GENERAL.name
        val soundUri = intent.getStringExtra(SmartAlarmScheduler.EXTRA_ALARM_SOUND_URI) ?: ""
        val note = intent.getStringExtra(SmartAlarmScheduler.EXTRA_ALARM_NOTE) ?: ""
        val contactId = intent.getLongExtra(SmartAlarmScheduler.EXTRA_CONTACT_ID, -1L)
        val contactName = intent.getStringExtra(SmartAlarmScheduler.EXTRA_CONTACT_NAME) ?: ""
        val contactPhone = intent.getStringExtra(SmartAlarmScheduler.EXTRA_CONTACT_PHONE) ?: ""
        val snoozeMinutes = intent.getIntExtra(SmartAlarmScheduler.EXTRA_SNOOZE_MINUTES, 5)
        val hour = intent.getIntExtra(SmartAlarmScheduler.EXTRA_HOUR, 7)
        val minute = intent.getIntExtra(SmartAlarmScheduler.EXTRA_MINUTE, 0)

        val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        when (intent.action) {
            SmartAlarmScheduler.ACTION_ALARM_DISMISS -> {
                AlarmAudioPlayer.stopRinging()
                notificationManager.cancel(alarmId.toInt())
                return
            }

            SmartAlarmScheduler.ACTION_ALARM_SNOOZE -> {
                AlarmAudioPlayer.stopRinging()
                notificationManager.cancel(alarmId.toInt())
                SmartAlarmScheduler.scheduleSnooze(
                    context, alarmId, snoozeMinutes, title, categoryName, soundUri, note,
                    contactId, contactName, contactPhone, hour, minute
                )
                return
            }

            SmartAlarmScheduler.ACTION_ALARM_TRIGGER -> {
                AlarmAudioPlayer.startRinging(context, soundUri)
                ensureChannel(notificationManager)

                val fullScreenIntent = Intent(context, AlarmRingingActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                    putExtras(intent)
                }
                val fullScreenPendingIntent = PendingIntent.getActivity(
                    context,
                    alarmId.toInt(),
                    fullScreenIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )

                val dismissIntent = Intent(context, AlarmReceiver::class.java).apply {
                    action = SmartAlarmScheduler.ACTION_ALARM_DISMISS
                    putExtra(SmartAlarmScheduler.EXTRA_ALARM_ID, alarmId)
                }
                val dismissPending = PendingIntent.getBroadcast(
                    context,
                    (alarmId * 10 + 1).toInt(),
                    dismissIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )

                val snoozeIntent = Intent(context, AlarmReceiver::class.java).apply {
                    action = SmartAlarmScheduler.ACTION_ALARM_SNOOZE
                    putExtras(intent)
                }
                val snoozePending = PendingIntent.getBroadcast(
                    context,
                    (alarmId * 10 + 2).toInt(),
                    snoozeIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )

                val category = enumValues<AlarmCategory>().firstOrNull { it.name == categoryName } ?: AlarmCategory.GENERAL
                val bodyText = when {
                    category == AlarmCategory.CALL_FRIEND && contactName.isNotBlank() -> "Reminder to call $contactName"
                    category == AlarmCategory.MESSAGE_FRIEND && contactName.isNotBlank() -> "Reminder to message $contactName"
                    note.isNotBlank() -> note
                    else -> String.format("%02d:%02d • Smart Alarm", hour, minute)
                }

                val builder = NotificationCompat.Builder(context, CHANNEL_ID)
                    .setSmallIcon(R.mipmap.ic_launcher)
                    .setContentTitle(title)
                    .setContentText(bodyText)
                    .setPriority(NotificationCompat.PRIORITY_MAX)
                    .setCategory(NotificationCompat.CATEGORY_ALARM)
                    .setAutoCancel(false)
                    .setOngoing(true)
                    .setFullScreenIntent(fullScreenPendingIntent, true)
                    .setContentIntent(fullScreenPendingIntent)
                    .addAction(0, "Snooze ${snoozeMinutes}m", snoozePending)
                    .addAction(0, "Dismiss", dismissPending)

                if ((category == AlarmCategory.CALL_FRIEND || category == AlarmCategory.MESSAGE_FRIEND) && (contactId > 0 || contactPhone.isNotBlank())) {
                    val actionLabel = if (category == AlarmCategory.CALL_FRIEND) "Call Now" else "Message Now"
                    val actionIntent = Intent(context, MainActivity::class.java).apply {
                        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                        putExtra(EXTRA_ACTION_TYPE, category.name)
                        putExtra(SmartAlarmScheduler.EXTRA_CONTACT_ID, contactId)
                        putExtra(SmartAlarmScheduler.EXTRA_CONTACT_PHONE, contactPhone)
                        putExtra(SmartAlarmScheduler.EXTRA_CONTACT_NAME, contactName)
                        putExtra(SmartAlarmScheduler.EXTRA_ALARM_ID, alarmId)
                    }
                    val actionPending = PendingIntent.getActivity(
                        context,
                        (alarmId * 10 + 3).toInt(),
                        actionIntent,
                        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                    )
                    builder.addAction(0, actionLabel, actionPending)
                }

                notificationManager.notify(alarmId.toInt(), builder.build())

                // Update Room alarm state (reschedule if repeating, disable if one-shot)
                val pendingResult = goAsync()
                CoroutineScope(Dispatchers.IO).launch {
                    try {
                        val dao = ConnectXDatabase.getInstance(context).smartAlarmDao()
                        val alarm = dao.getAlarmById(alarmId)
                        if (alarm != null) {
                            if (alarm.repeatDaysMask != 0) {
                                val nextMillis = SmartAlarmScheduler.scheduleAlarm(context, alarm)
                                dao.updateAlarm(alarm.copy(nextTriggerMillis = nextMillis))
                            } else {
                                dao.updateAlarm(alarm.copy(enabled = false, nextTriggerMillis = 0L))
                            }
                        }
                    } finally {
                        pendingResult.finish()
                    }
                }
            }
        }
    }

    private fun ensureChannel(manager: NotificationManager) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "ConnectX Smart Alarms",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "High-priority notifications for ConnectX Smart Alarms and reminders"
                enableVibration(true)
            }
            manager.createNotificationChannel(channel)
        }
    }

    companion object {
        const val CHANNEL_ID = "connectx_smart_alarms"
        const val EXTRA_ACTION_TYPE = "extra_alarm_action_type"
    }
}
