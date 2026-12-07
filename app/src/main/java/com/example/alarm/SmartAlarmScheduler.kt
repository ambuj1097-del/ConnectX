package com.example.alarm

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.media.RingtoneManager
import android.os.Build
import com.example.MainActivity
import com.example.data.local.SmartAlarmEntity
import java.util.Calendar

data class AlarmSoundOption(
    val title: String,
    val uriString: String
)

object SmartAlarmScheduler {
    const val ACTION_ALARM_TRIGGER = "com.example.connectx.ACTION_ALARM_TRIGGER"
    const val ACTION_ALARM_SNOOZE = "com.example.connectx.ACTION_ALARM_SNOOZE"
    const val ACTION_ALARM_DISMISS = "com.example.connectx.ACTION_ALARM_DISMISS"
    const val EXTRA_ALARM_ID = "extra_alarm_id"
    const val EXTRA_ALARM_TITLE = "extra_alarm_title"
    const val EXTRA_ALARM_CATEGORY = "extra_alarm_category"
    const val EXTRA_ALARM_SOUND_URI = "extra_alarm_sound_uri"
    const val EXTRA_ALARM_NOTE = "extra_alarm_note"
    const val EXTRA_CONTACT_ID = "extra_contact_id"
    const val EXTRA_CONTACT_NAME = "extra_contact_name"
    const val EXTRA_CONTACT_PHONE = "extra_contact_phone"
    const val EXTRA_SNOOZE_MINUTES = "extra_snooze_minutes"
    const val EXTRA_HOUR = "extra_hour"
    const val EXTRA_MINUTE = "extra_minute"

    fun canScheduleExactAlarms(context: Context): Boolean {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            alarmManager.canScheduleExactAlarms()
        } else {
            true
        }
    }

    fun computeNextTriggerMillis(hour: Int, minute: Int, repeatDaysMask: Int, fromMillis: Long = System.currentTimeMillis()): Long {
        val now = Calendar.getInstance().apply { timeInMillis = fromMillis }
        val candidate = Calendar.getInstance().apply {
            timeInMillis = fromMillis
            set(Calendar.HOUR_OF_DAY, hour)
            set(Calendar.MINUTE, minute)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }

        if (repeatDaysMask == 0) {
            if (candidate.timeInMillis <= now.timeInMillis) {
                candidate.add(Calendar.DAY_OF_YEAR, 1)
            }
            return candidate.timeInMillis
        }

        for (offset in 0..7) {
            val test = (candidate.clone() as Calendar).apply {
                add(Calendar.DAY_OF_YEAR, offset)
            }
            val dayBit = calendarDayToBit(test.get(Calendar.DAY_OF_WEEK))
            if ((repeatDaysMask and (1 shl dayBit)) != 0 && test.timeInMillis > now.timeInMillis) {
                return test.timeInMillis
            }
        }
        candidate.add(Calendar.DAY_OF_YEAR, 1)
        return candidate.timeInMillis
    }

    private fun calendarDayToBit(dayOfWeek: Int): Int = when (dayOfWeek) {
        Calendar.MONDAY -> 0
        Calendar.TUESDAY -> 1
        Calendar.WEDNESDAY -> 2
        Calendar.THURSDAY -> 3
        Calendar.FRIDAY -> 4
        Calendar.SATURDAY -> 5
        Calendar.SUNDAY -> 6
        else -> 0
    }

    fun scheduleAlarm(context: Context, alarm: SmartAlarmEntity): Long {
        val triggerAt = computeNextTriggerMillis(alarm.hour, alarm.minute, alarm.repeatDaysMask)
        scheduleAtMillis(context, alarm, triggerAt)
        return triggerAt
    }

    fun scheduleSnooze(context: Context, alarmId: Long, snoozeMinutes: Int, title: String, category: String, soundUri: String, note: String, contactId: Long, contactName: String, contactPhone: String, hour: Int, minute: Int) {
        val triggerAt = System.currentTimeMillis() + (snoozeMinutes.coerceAtLeast(1) * 60_000L)
        val intent = buildTriggerIntent(
            context, alarmId, title, category, soundUri, note, contactId, contactName, contactPhone, snoozeMinutes, hour, minute
        )
        schedulePendingIntent(context, alarmId.toInt(), triggerAt, intent)
    }

    fun scheduleQuickTest(context: Context, alarm: SmartAlarmEntity, delaySeconds: Int = 5): Long {
        val triggerAt = System.currentTimeMillis() + delaySeconds * 1000L
        scheduleAtMillis(context, alarm, triggerAt)
        return triggerAt
    }

    private fun scheduleAtMillis(context: Context, alarm: SmartAlarmEntity, triggerAtMillis: Long) {
        val intent = buildTriggerIntent(
            context = context,
            alarmId = alarm.id,
            title = alarm.title,
            category = alarm.category.name,
            soundUri = alarm.soundUri,
            note = alarm.taskNote,
            contactId = alarm.linkedContactId ?: -1L,
            contactName = alarm.linkedContactName ?: "",
            contactPhone = alarm.linkedContactPhone ?: "",
            snoozeMinutes = alarm.snoozeMinutes,
            hour = alarm.hour,
            minute = alarm.minute
        )
        schedulePendingIntent(context, alarm.id.toInt(), triggerAtMillis, intent)
    }

    private fun buildTriggerIntent(
        context: Context,
        alarmId: Long,
        title: String,
        category: String,
        soundUri: String,
        note: String,
        contactId: Long,
        contactName: String,
        contactPhone: String,
        snoozeMinutes: Int,
        hour: Int,
        minute: Int
    ): Intent {
        return Intent(context, AlarmReceiver::class.java).apply {
            action = ACTION_ALARM_TRIGGER
            putExtra(EXTRA_ALARM_ID, alarmId)
            putExtra(EXTRA_ALARM_TITLE, title)
            putExtra(EXTRA_ALARM_CATEGORY, category)
            putExtra(EXTRA_ALARM_SOUND_URI, soundUri)
            putExtra(EXTRA_ALARM_NOTE, note)
            putExtra(EXTRA_CONTACT_ID, contactId)
            putExtra(EXTRA_CONTACT_NAME, contactName)
            putExtra(EXTRA_CONTACT_PHONE, contactPhone)
            putExtra(EXTRA_SNOOZE_MINUTES, snoozeMinutes)
            putExtra(EXTRA_HOUR, hour)
            putExtra(EXTRA_MINUTE, minute)
        }
    }

    private fun schedulePendingIntent(context: Context, requestCode: Int, triggerAtMillis: Long, intent: Intent) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val pendingIntent = PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val showIntent = PendingIntent.getActivity(
            context,
            requestCode,
            Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        if (canScheduleExactAlarms(context)) {
            val info = AlarmManager.AlarmClockInfo(triggerAtMillis, showIntent)
            alarmManager.setAlarmClock(info, pendingIntent)
        } else {
            alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pendingIntent)
        }
    }

    fun cancelAlarm(context: Context, alarmId: Long) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val intent = Intent(context, AlarmReceiver::class.java).apply {
            action = ACTION_ALARM_TRIGGER
        }
        val pendingIntent = PendingIntent.getBroadcast(
            context,
            alarmId.toInt(),
            intent,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        )
        if (pendingIntent != null) {
            alarmManager.cancel(pendingIntent)
            pendingIntent.cancel()
        }
    }

    fun getAvailableAlarmSounds(context: Context): List<AlarmSoundOption> {
        val defaultUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)?.toString() ?: ""
        val options = mutableListOf(AlarmSoundOption("Default Alarm", defaultUri))
        try {
            val manager = RingtoneManager(context).apply {
                setType(RingtoneManager.TYPE_ALARM)
            }
            val cursor = manager.cursor
            while (cursor != null && cursor.moveToNext() && options.size < 12) {
                val title = cursor.getString(RingtoneManager.TITLE_COLUMN_INDEX) ?: continue
                val uri = manager.getRingtoneUri(cursor.position)?.toString() ?: continue
                if (options.none { it.uriString == uri }) {
                    options.add(AlarmSoundOption(title, uri))
                }
            }
        } catch (_: Exception) {
            // Fallback to default alarm if ringtone query fails on restricted devices
        }
        return options
    }

    fun formatRepeatDays(mask: Int): String {
        if (mask == 0) return "Once"
        if (mask == 0b1111111) return "Every day"
        if (mask == 0b0011111) return "Weekdays"
        if (mask == 0b1100000) return "Weekends"
        val labels = listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")
        return labels.filterIndexed { index, _ -> (mask and (1 shl index)) != 0 }.joinToString(", ")
    }
}
