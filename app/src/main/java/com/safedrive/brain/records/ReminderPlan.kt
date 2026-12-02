package com.safedrive.brain.records

import com.safedrive.brain.RecordType
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeParseException

/** One alarm to set: when [atMillis] comes, show the reminder [recordId]. */
data class ReminderAlarm(val recordId: String, val atMillis: Long)

/**
 * #54: each reminder rings once, whether the in-process timer or the fallback alarm gets there first.
 * Keyed by [ReminderNotice.ringKey]. Lives for the process (if the process died, the timer never ran,
 * so the alarm is the only one left to ring).
 */
class RingGuard {
    private val rung = mutableSetOf<String>()

    /** True the first time for [key], false after that. */
    @Synchronized
    fun firstRing(key: String): Boolean = rung.add(key)
}

/** How a reminder notification is shown (Beni's review of #30). Pure, so it is unit-tested. */
data class ReminderStyle(val channelId: String, val channelName: String, val urgent: Boolean, val silent: Boolean)

object ReminderNotice {
    /**
     * `AlarmManager.setWindow` length: the reminder rings within 10 minutes after its time. Android 12+
     * stretches any shorter window to 10 minutes anyway. (`setAndAllowWhileIdle` may be deferred by up
     * to 75% of the time left: measured on the phone with #31's timer.) No exact-alarm permission.
     */
    const val WINDOW_MS = 10 * 60_000L

    /** The smallest window asked for (#54, approved by Beni). */
    const val MIN_WINDOW_MS = 30_000L

    /**
     * #54: the window for one alarm, from the time left when it is set: 20% of it, between
     * [MIN_WINDOW_MS] and [WINDOW_MS] (3 min → 36 s, 2 h → 10 min, already past → 30 s). Android 12+
     * treats anything under 10 minutes as best effort only, so near reminders also get an in-process
     * timer (ReminderScheduler); this window keeps the fallback alarm as tight as the system allows.
     */
    fun windowMs(leftMs: Long): Long = (leftMs / 5).coerceIn(MIN_WINDOW_MS, WINDOW_MS)

    /**
     * The key for "this reminder already rang": the id plus its time, so a reminder whose time was
     * edited after it rang rings again at the new time.
     */
    fun ringKey(recordId: String, time: String?): String = "$recordId@${time.orEmpty()}"

    /**
     * While Drive Mode is on: a low-importance, silent channel (no heads-up popping over the drive
     * screen). Otherwise a normal high-importance reminder.
     */
    fun style(driving: Boolean): ReminderStyle =
        if (driving) ReminderStyle("reminders_driving", "תזכורות בזמן נהיגה", urgent = false, silent = true)
        else ReminderStyle("reminders", "תזכורות", urgent = true, silent = false)

    /**
     * Each reminder's PendingIntent is told apart by its data URI, not by a hash of the id (two ids
     * with one hash would overwrite each other; extras don't count for PendingIntent identity).
     */
    fun dataUri(recordId: String): String = "safedrive://reminder/$recordId"

    /** What the lock screen shows (public version): no reminder text. */
    const val PUBLIC_TITLE = "תזכורת"
}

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
