package com.safedrive.system

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Our own reply, re-posted by WhatsApp right after a send, must not count as a new message. */
class RecentRepliesTest {
    private var now = 0L
    private val recent = RecentReplies(windowMillis = 60_000L, now = { now })

    @Test fun sameKeyAndTextIsAnEcho() {
        recent.record("k1", "בדרך, אגיע בעוד רבע שעה")
        now = 300
        assertTrue(recent.isEcho("k1", "בדרך, אגיע בעוד רבע שעה", 1_000))
    }

    @Test fun expiresAfterTheWindow() {
        recent.record("k1", "ok")
        now = 60_001
        assertFalse(recent.isEcho("k1", "ok", 1_000))
    }

    @Test fun otherConversationIsNotAnEcho() {
        recent.record("k1", "ok")
        assertFalse(recent.isEcho("k2", "ok", 1_000))
    }

    @Test fun differentTextIsNotAnEcho() {
        recent.record("k1", "ok")
        assertFalse(recent.isEcho("k1", "something else", 1_000))
    }

    // Review of #17: the contact may answer with the same words right after our reply.
    @Test fun theContactsSameWordsAtALaterTimeAreNotAnEcho() {
        recent.record("k1", "בסדר")
        assertTrue(recent.isEcho("k1", "בסדר", 2_000))   // WhatsApp's re-post of our reply
        assertTrue(recent.isEcho("k1", "בסדר", 2_000))   // the same post again
        assertFalse(recent.isEcho("k1", "בסדר", 3_000))  // the contact's own "בסדר" a moment later
    }

    @Test fun twoRepliesWithTheSameWordsGiveTwoEchoes() {
        recent.record("k1", "ok")
        recent.record("k1", "ok")
        assertTrue(recent.isEcho("k1", "ok", 2_000))
        assertTrue(recent.isEcho("k1", "ok", 5_000))
        assertFalse(recent.isEcho("k1", "ok", 9_000))
    }
}
