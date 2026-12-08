package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.alarm.SmartAlarmScheduler
import com.example.data.local.AlarmCategory
import com.example.data.local.ConnectXDatabase
import com.example.data.local.SmartAlarmEntity
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.Calendar

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

    private lateinit var context: Context
    private lateinit var db: ConnectXDatabase

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, ConnectXDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    }

    @After
    fun teardown() {
        db.close()
    }

    @Test
    fun `app name matches ConnectX`() {
        val appName = context.getString(R.string.app_name)
        assertEquals("ConnectX", appName)
    }

    @Test
    fun `smart alarm scheduler and Room alarm DAO persist alarms`() = runBlocking {
        val base = Calendar.getInstance().apply {
            set(2026, Calendar.DECEMBER, 6, 8, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

        val nextMillis = SmartAlarmScheduler.computeNextTriggerMillis(
            hour = 9,
            minute = 30,
            repeatDaysMask = 0,
            fromMillis = base
        )
        assertTrue(nextMillis > base)
        assertEquals("Once", SmartAlarmScheduler.formatRepeatDays(0))
        assertEquals("Weekdays", SmartAlarmScheduler.formatRepeatDays(0b0011111))

        val id = db.smartAlarmDao().insertAlarm(
            SmartAlarmEntity(
                title = "Call Elena",
                hour = 9,
                minute = 30,
                category = AlarmCategory.CALL_FRIEND,
                linkedContactName = "Elena Vance"
            )
        )
        assertTrue(id > 0)
        assertEquals(1, db.smartAlarmDao().observeAllAlarms().first().size)
    }
}
