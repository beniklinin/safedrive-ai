package com.safedrive.brain.records

import com.safedrive.brain.RecordType
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeParseException

/** One alarm to set: when [atMillis] comes, show the reminder [recordId]. */
data class ReminderAlarm(val recordId: String, val atMillis: Long)

/**
 * Which reminders need an alarm (#28 step 2). Pure, so it is unit-tested with a fixed clock/zone:
 * reminders only, not done, with a valid time that is still in the future. A reminder whose time
 * has already passed is not rung late (it stays visible on the "הרשומות שלי" screen).
 */
object ReminderPlan {
    fun alarms(records: List<StoredRecord>, nowMillis: Long, zone: ZoneId = ZoneId.systemDefault()): List<ReminderAlarm> =
        records.asSequence()
            .filter { it.type == RecordType.REMINDER && !it.done }
            .mapNotNull { r -> toMillis(r.time, zone)?.let { ReminderAlarm(r.id, it) } }
            .filter { it.atMillis > nowMillis }
            .sortedBy { it.atMillis }
            .toList()

    /** ISO local date-time ("2026-11-23T08:00") in [zone]; null when missing or unparsable. */
    fun toMillis(time: String?, zone: ZoneId): Long? {
        if (time.isNullOrBlank()) return null
        return try {
            LocalDateTime.parse(time).atZone(zone).toInstant().toEpochMilli()
        } catch (e: DateTimeParseException) {
            null
        }
    }
}
