package com.safedrive.brain.metrics

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** SPEC 8 timing log summary: p50 / p90 / share within 2.5 s. */
class LatencyStatsTest {
    @Test fun emptyHasNoSummary() = assertNull(LatencyStats().summary())

    @Test fun percentilesAndShareWithinTarget() {
        val s = LatencyStats()
        listOf(900L, 1_200, 1_400, 1_800, 2_000, 2_200, 2_400, 2_600, 3_100, 4_000).forEach(s::record)
        val sum = s.summary()!!
        assertEquals(10, sum.count)
        assertEquals(2_200L, sum.p50)
        assertEquals(4_000L, sum.p90)
        assertEquals(0.7, sum.withinTarget, 1e-9) // 7 of 10 within 2.5 s
    }

    @Test fun keepsOnlyTheLastSamples() {
        val s = LatencyStats(capacity = 3)
        listOf(9_000L, 100, 200, 300).forEach(s::record)
        assertEquals(3, s.summary()!!.count)
        assertEquals(300L, s.summary()!!.p90)
    }
}
