package com.safedrive.brain.records

import com.safedrive.brain.RecordType
import java.time.LocalDate
import java.time.LocalDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** The "הרשומות שלי" screen's data (#28 step 3): grouping, order, labels, export text. */
class RecordsViewTest {
    private val today = LocalDate.of(2026, 11, 23)
    private var n = 0
    private fun rec(type: RecordType, text: String, time: String? = null, done: Boolean = false) =
        StoredRecord("id${++n}", type, text, time, createdAt = 1_000L - n, done = done) // newest first, as stored

    @Test fun groupsInAFixedOrderAndSkipsEmptyOnes() {
        val records = listOf(rec(RecordType.NOTE, "פתק"), rec(RecordType.TRIP_LOG, "נסיעה"), rec(RecordType.REMINDER, "להתקשר", "2026-11-23T19:00"))
        val s = RecordsView.sections(records)
        assertEquals(listOf("תזכורות", "פתקים", "יומן נסיעות"), s.map { it.title })
    }

    @Test fun remindersSoonestFirstWithUntimedLast() {
        val s = RecordsView.sections(
            listOf(
                rec(RecordType.REMINDER, "בלי זמן"),
                rec(RecordType.REMINDER, "מחר", "2026-11-24T08:00"),
                rec(RecordType.REMINDER, "הערב", "2026-11-23T19:00"),
                rec(RecordType.REMINDER, "שבור", "מחר בשמונה"),
            ),
        ).single()
        assertEquals(listOf("הערב", "מחר", "בלי זמן", "שבור"), s.items.map { it.text })
    }

    @Test fun openTasksBeforeDoneOnesNewestFirstInside() {
        val s = RecordsView.sections(
            listOf(rec(RecordType.TASK, "חדשה גמורה", done = true), rec(RecordType.TASK, "פתוחה חדשה"), rec(RecordType.TASK, "פתוחה ישנה")),
        ).single()
        assertEquals(listOf("פתוחה חדשה", "פתוחה ישנה", "חדשה גמורה"), s.items.map { it.text })
    }

    @Test fun timeLabels() {
        assertEquals("היום 19:00", RecordsView.timeLabel("2026-11-23T19:00", today))
        assertEquals("מחר 08:05", RecordsView.timeLabel("2026-11-24T08:05", today))
        assertEquals("30/11 08:00", RecordsView.timeLabel("2026-11-30T08:00", today))
        assertEquals("מחר בשמונה", RecordsView.timeLabel("מחר בשמונה", today)) // unreadable: shown as is
        assertEquals("", RecordsView.timeLabel(null, today))
    }

    @Test fun isoRoundTrip() {
        val t = LocalDateTime.of(2026, 11, 24, 8, 5)
        assertEquals("2026-11-24T08:05", RecordsView.iso(t))
        assertEquals(t, RecordsView.parse(RecordsView.iso(t)))
        assertNull(RecordsView.parse("garbage"))
    }

    @Test fun shareTextPerSection() {
        val tasks = RecordsView.sections(listOf(rec(RecordType.TASK, "חלב", done = true), rec(RecordType.TASK, "לחם"))).single()
        assertEquals("משימות\n☐ לחם\n☑ חלב", RecordsView.shareText(tasks, today))
        val reminders = RecordsView.sections(listOf(rec(RecordType.REMINDER, "להתקשר לחשמלאי", "2026-11-24T08:00"))).single()
        assertEquals("תזכורות\n• להתקשר לחשמלאי (מחר 08:00)", RecordsView.shareText(reminders, today))
    }
}
