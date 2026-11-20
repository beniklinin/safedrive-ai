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
        assertTrue(recent.isEcho("k1", "בדרך, אגיע בעוד רבע שעה"))
    }

    @Test fun expiresAfterTheWindow() {
        recent.record("k1", "ok")
        now = 60_001
        assertFalse(recent.isEcho("k1", "ok"))
    }

    @Test fun otherConversationIsNotAnEcho() {
        recent.record("k1", "ok")
        assertFalse(recent.isEcho("k2", "ok"))
    }

    @Test fun differentTextIsNotAnEcho() {
        recent.record("k1", "ok")
        assertFalse(recent.isEcho("k1", "something else"))
    }
}
