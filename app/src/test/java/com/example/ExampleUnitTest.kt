package com.example

import com.example.alarm.SmartAlarmScheduler
import com.example.data.firebase.FirestoreChat
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

class ExampleUnitTest {
    @Test
    fun smartAlarmTriggerComputesNextOccurrence() {
        val base = Calendar.getInstance().apply {
            set(2026, Calendar.DECEMBER, 6, 8, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

        val sameDayTrigger = SmartAlarmScheduler.computeNextTriggerMillis(
            hour = 9,
            minute = 30,
            repeatDaysMask = 0,
            fromMillis = base
        )
        assertTrue(sameDayTrigger > base)

        val nextDayTrigger = SmartAlarmScheduler.computeNextTriggerMillis(
            hour = 7,
            minute = 0,
            repeatDaysMask = 0,
            fromMillis = base
        )
        assertTrue(nextDayTrigger > sameDayTrigger)
    }

    @Test
    fun repeatDaysFormattingIsAccurate() {
        assertEquals("Once", SmartAlarmScheduler.formatRepeatDays(0))
        assertEquals("Every day", SmartAlarmScheduler.formatRepeatDays(0b1111111))
        assertEquals("Weekdays", SmartAlarmScheduler.formatRepeatDays(0b0011111))
        assertEquals("Weekends", SmartAlarmScheduler.formatRepeatDays(0b1100000))
        assertEquals("Mon, Wed, Fri", SmartAlarmScheduler.formatRepeatDays(0b0010101))
    }

    @Test
    fun firestoreDirectChatResolvesPeerTitleAndUid() {
        val chat = FirestoreChat(
            id = "dm_userA_userB",
            title = "Fallback",
            groupChat = false,
            memberUids = listOf("userA", "userB"),
            participantNames = mapOf("userA" to "Alice", "userB" to "Bob")
        )
        assertEquals("Bob", chat.displayTitleFor("userA"))
        assertEquals("Alice", chat.displayTitleFor("userB"))
        assertEquals("userB", chat.peerUidFor("userA"))
        assertEquals("userA", chat.peerUidFor("userB"))

        val group = chat.copy(title = "Project Team", groupChat = true)
        assertEquals("Project Team", group.displayTitleFor("userA"))
        assertNull(group.peerUidFor("userA"))
    }
}
