package com.safedrive.brain.metrics

/**
 * SPEC 8: "זמן מסיום דיבור עד תחילת תשובה קולית: עד 2.5 שניות", measured with "לוג זמנים בכל שלב".
 * One sample per driver turn: recognition after the end of speech + our work until the reply
 * starts. Numbers only, never content. Kept in memory (last [capacity] turns).
 */
class LatencyStats(private val capacity: Int = 200) {
    private val samples = ArrayDeque<Long>()

    @Synchronized
    fun record(ms: Long) {
        samples.addLast(ms)
        while (samples.size > capacity) samples.removeFirst()
    }

    data class Summary(val count: Int, val p50: Long, val p90: Long, val withinTarget: Double)

    @Synchronized
    fun summary(targetMs: Long = TARGET_MS): Summary? {
        if (samples.isEmpty()) return null
        val s = samples.sorted()
        fun pct(p: Double) = s[minOf(s.size - 1, (s.size * p).toInt())]
        return Summary(s.size, pct(0.5), pct(0.9), s.count { it <= targetMs }.toDouble() / s.size)
    }

    companion object {
        const val TARGET_MS = 2_500L

        /** The app-wide stats (shown on the voice debug screen). */
        val app = LatencyStats()
    }
}
