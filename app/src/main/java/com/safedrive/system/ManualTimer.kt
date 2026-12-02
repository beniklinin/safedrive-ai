package com.safedrive.system

/**
 * Time limit for a manual Drive Mode (DECISIONS 2026-11-23): anyone near the phone can say "yes",
 * so a manual Drive Mode without the car ends by itself. A tap on the screen starts it again.
 * Pure, unit-tested. Times are wall-clock milliseconds; 0 means "no deadline".
 */
object ManualTimer {
    const val DEFAULT_MINUTES = 60

    fun deadline(now: Long, minutes: Int): Long = now + minutes.coerceAtLeast(1) * 60_000L

    fun isExpired(deadline: Long, now: Long): Boolean = deadline > 0 && now >= deadline
}
