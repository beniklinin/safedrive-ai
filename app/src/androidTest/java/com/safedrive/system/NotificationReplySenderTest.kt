package com.safedrive.system

import android.app.PendingIntent
import android.content.Intent
import androidx.core.app.RemoteInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.safedrive.contract.SourceApp
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith

/** The notification's reply action was cancelled (notification gone): not sent, and the entry is dropped. */
@RunWith(AndroidJUnit4::class)
class NotificationReplySenderTest {
    @Test
    fun cancelledReplyActionIsNotSentAndIsForgotten() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val intent = PendingIntent.getBroadcast(
            context, 4242, Intent("com.safedrive.test.NO_RECEIVER").setPackage(context.packageName),
            PendingIntent.FLAG_IMMUTABLE,
        )
        intent.cancel()
        val input = RemoteInput.Builder("reply").build()
        val registry = ReplyRegistry<ReplyTarget>()
        val id = registry.put("test-key", "Test Sender", SourceApp.WHATSAPP, false, ReplyTarget(intent, arrayOf(input), input))

        val sent = NotificationReplySender(context, registry, RecentReplies()).sendReply(id, "made-up reply")

        assertFalse(sent)
        assertNull(registry.get(id))
    }
}
