package com.safedrive.system

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ManualTimerTest {
    private val now = 1_700_000_000_000L

    @Test fun deadlineIsSixtyMinutesAhead() =
        assertEquals(now + 60 * 60_000L, ManualTimer.deadline(now, ManualTimer.DEFAULT_MINUTES))

    @Test fun deadlineIsAtLeastOneMinute() =
        assertEquals(now + 60_000L, ManualTimer.deadline(now, 0))

    @Test fun notExpiredBeforeDeadline() =
        assertFalse(ManualTimer.isExpired(deadline = now + 1, now = now))

    @Test fun expiredAtAndAfterDeadline() {
        assertTrue(ManualTimer.isExpired(deadline = now, now = now))
        assertTrue(ManualTimer.isExpired(deadline = now, now = now + 1))
    }

    @Test fun noDeadlineNeverExpires() =
        assertFalse(ManualTimer.isExpired(deadline = 0L, now = now))
}
