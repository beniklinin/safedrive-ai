package com.safedrive.brain.records

import com.safedrive.brain.RecordType
import java.time.LocalDateTime
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Which reminders get an alarm (#28 step 2). Fixed zone + clock: Israel time, 22.11.2026 12:00. */
class ReminderPlanTest {
    private val zone = ZoneId.of("Asia/Jerusalem")
    private val now = LocalDateTime.of(2026, 11, 22, 12, 0).atZone(zone).toInstant().toEpochMilli()

    private fun rec(id: String, type: RecordType, time: String?, done: Boolean = false) =
        StoredRecord(id, type, "טקסט", time, createdAt = 0, done = done)

    private fun millis(iso: String) = LocalDateTime.parse(iso).atZone(zone).toInstant().toEpochMilli()

    @Test fun futureRemindersGetAnAlarmAtTheirLocalTimeSoonestFirst() {
        val alarms = ReminderPlan.alarms(
            listOf(rec("b", RecordType.REMINDER, "2026-11-23T08:00"), rec("a", RecordType.REMINDER, "2026-11-22T19:00")),
            now, zone,
        )
        assertEquals(listOf(ReminderAlarm("a", millis("2026-11-22T19:00")), ReminderAlarm("b", millis("2026-11-23T08:00"))), alarms)
    }

    @Test fun pastDoneUntimedAndNonReminderRecordsGetNone() {
        val alarms = ReminderPlan.alarms(
            listOf(
                rec("past", RecordType.REMINDER, "2026-11-22T11:59"),
                rec("now", RecordType.REMINDER, "2026-11-22T12:00"),
                rec("done", RecordType.REMINDER, "2026-11-23T08:00", done = true),
                rec("untimed", RecordType.REMINDER, null),
                rec("garbage", RecordType.REMINDER, "מחר בשמונה"),
                rec("note", RecordType.NOTE, "2026-11-23T08:00"),
                rec("task", RecordType.TASK, "2026-11-23T08:00"),
            ),
            now, zone,
        )
        assertEquals(emptyList<ReminderAlarm>(), alarms)
    }

    @Test fun parsesIsoLocalTimesInTheGivenZone() {
        assertEquals(millis("2026-11-23T08:00"), ReminderPlan.toMillis("2026-11-23T08:00", zone))
        assertNull(ReminderPlan.toMillis("", zone))
        assertNull(ReminderPlan.toMillis("23/11 08:00", zone))
    }

    // ---------------------------------------------------------------- Beni's review of #30

    @Test fun alarmsRingWithinATenMinuteWindow() = assertEquals(10 * 60_000L, ReminderNotice.WINDOW_MS)

    @Test fun whileDrivingRemindersAreQuietWithNoHeadsUp() {
        val driving = ReminderNotice.style(driving = true)
        assertEquals(false, driving.urgent)
        assertEquals(true, driving.silent)
        val parked = ReminderNotice.style(driving = false)
        assertEquals(true, parked.urgent)
        assertEquals(false, parked.silent)
        assertNotEquals(driving.channelId, parked.channelId) // channel importance can't change after creation
    }

    @Test fun eachReminderGetsItsOwnPendingIntentEvenWhenIdHashesCollide() {
        assertEquals("Aa".hashCode(), "BB".hashCode()) // the collision the old requestCode allowed
        assertNotEquals(ReminderNotice.dataUri("Aa"), ReminderNotice.dataUri("BB"))
        assertEquals("safedrive://reminder/id-1", ReminderNotice.dataUri("id-1"))
    }

    @Test fun theLockScreenShowsNoReminderText() = assertEquals("תזכורת", ReminderNotice.PUBLIC_TITLE)

    // ---------------------------------------------------------------- #54: near reminders on time

    @Test fun windowIsAFifthOfTheTimeLeftBetweenThirtySecondsAndTenMinutes() {
        assertEquals(36_000L, ReminderNotice.windowMs(3 * 60_000L)) // "בעוד 3 דקות"
        assertEquals(10 * 60_000L, ReminderNotice.windowMs(2 * 60 * 60_000L)) // 2 h: capped
        assertEquals(30_000L, ReminderNotice.windowMs(60_000L)) // 1 min: floor
        assertEquals(30_000L, ReminderNotice.windowMs(0L)) // already due
        assertEquals(30_000L, ReminderNotice.windowMs(-5_000L)) // already past
    }

    @Test fun aReminderRingsOnlyOnceButAgainAfterItsTimeChanged() {
        val guard = RingGuard()
        val first = ReminderNotice.ringKey("r1", "2026-11-28T08:00")
        assertTrue(guard.firstRing(first)) // the timer
        assertFalse(guard.firstRing(first)) // the fallback alarm, later: skipped
        assertTrue(guard.firstRing(ReminderNotice.ringKey("r1", "2026-11-28T09:00"))) // edited time
        assertTrue(guard.firstRing(ReminderNotice.ringKey("r2", "2026-11-28T08:00"))) // another reminder
    }
}
