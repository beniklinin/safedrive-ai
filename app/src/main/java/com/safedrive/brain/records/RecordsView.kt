package com.safedrive.brain.records

import com.safedrive.brain.RecordType
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeParseException

/** One group on the "הרשומות שלי" screen. */
data class RecordSection(val type: RecordType, val title: String, val items: List<StoredRecord>)

/**
 * What the "הרשומות שלי" screen shows (#28 step 3), kept pure so it is unit-tested without Android:
 * grouping, order, time labels and the text that is exported / shared.
 */
object RecordsView {
    /** Fixed order: what has a time first, then lists, then free notes, then the trip log. */
    private val ORDER = listOf(RecordType.REMINDER, RecordType.TASK, RecordType.NOTE, RecordType.TRIP_LOG)

    fun title(type: RecordType): String = when (type) {
        RecordType.REMINDER -> "תזכורות"
        RecordType.TASK -> "משימות"
        RecordType.NOTE -> "פתקים"
        RecordType.TRIP_LOG -> "יומן נסיעות"
    }

    /**
     * Non-empty groups in [ORDER]. Reminders: soonest first (no / invalid time last). Tasks: open
     * before done. Everything else: newest first, as stored.
     */
    fun sections(records: List<StoredRecord>): List<RecordSection> = ORDER.mapNotNull { type ->
        val items = records.filter { it.type == type }
        if (items.isEmpty()) return@mapNotNull null
        val sorted = when (type) {
            RecordType.REMINDER -> items.sortedWith(compareBy(nullsLast()) { parse(it.time) })
            RecordType.TASK -> items.sortedBy { it.done } // stable: newest first inside each group
            else -> items
        }
        RecordSection(type, title(type), sorted)
    }

    /** "היום 19:00", "מחר 08:00", "23/11 08:00"; the raw value if it can't be read; "" if none. */
    fun timeLabel(time: String?, today: LocalDate): String {
        if (time.isNullOrBlank()) return ""
        val t = parse(time) ?: return time
        val hhmm = "%02d:%02d".format(t.hour, t.minute)
        return when (t.toLocalDate()) {
            today -> "היום $hhmm"
            today.plusDays(1) -> "מחר $hhmm"
            else -> "${t.dayOfMonth}/${t.monthValue} $hhmm"
        }
    }

    /** "2026-11-23T08:00": the format records are stored in (same as the intent model's). */
    fun iso(t: LocalDateTime): String = "%04d-%02d-%02dT%02d:%02d".format(t.year, t.monthValue, t.dayOfMonth, t.hour, t.minute)

    fun parse(time: String?): LocalDateTime? = try {
        time?.let(LocalDateTime::parse)
    } catch (e: DateTimeParseException) {
        null
    }

    /** Plain text for the share sheet: one line per record, tasks with a box, reminders with their time. */
    fun shareText(section: RecordSection, today: LocalDate): String =
        (listOf(section.title) + section.items.map { r ->
            val box = if (r.type == RecordType.TASK) (if (r.done) "☑ " else "☐ ") else "• "
            val time = timeLabel(r.time, today).let { if (it.isEmpty()) "" else " ($it)" }
            box + r.text + time
        }).joinToString("\n")
}
