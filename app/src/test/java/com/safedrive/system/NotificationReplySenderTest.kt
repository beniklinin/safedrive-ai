package com.safedrive.system

import android.content.ContextWrapper
import org.junit.Assert.assertFalse
import org.junit.Test

/** A reply whose notification is gone is not sent; the brain then keeps the draft (contract, 27.11). */
class NotificationReplySenderTest {
    @Test
    fun unknownOrExpiredIdIsNotSent() {
        // The unknown-id path returns before touching the Context, so a stub stands in (isReturnDefaultValues).
        val sender = NotificationReplySender(ContextWrapper(null), ReplyRegistry(), RecentReplies())
        assertFalse(sender.sendReply("no-such-id", "made-up reply"))
    }
}
