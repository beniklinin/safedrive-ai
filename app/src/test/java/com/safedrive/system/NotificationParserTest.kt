package com.safedrive.system

import com.safedrive.contract.SourceApp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NotificationParserTest {
    private fun raw(
        pkg: String = "com.whatsapp",
        key: String = "k1",
        sender: String? = "Dana",
        text: String? = "hi",
        ts: Long = 1000,
        summary: Boolean = false,
        group: Boolean = false,
        ongoing: Boolean = false,
    ) = RawNotification(key, pkg, summary, null, group, sender, text, ts, ongoing)

    @Test
    fun mapsSupportedPackages() {
        assertEquals(SourceApp.WHATSAPP, NotificationParser().parse(raw(pkg = "com.whatsapp"))?.app)
        assertEquals(SourceApp.WHATSAPP, NotificationParser().parse(raw(pkg = "com.whatsapp.w4b"))?.app)
        assertEquals(SourceApp.SMS, NotificationParser().parse(raw(pkg = "com.google.android.apps.messaging"))?.app)
        assertEquals(SourceApp.SMS, NotificationParser().parse(raw(pkg = "com.samsung.android.messaging"))?.app)
    }

    @Test
    fun ignoresOtherApps() {
        assertNull(NotificationParser().parse(raw(pkg = "org.telegram.messenger")))
        assertNull(NotificationParser().parse(raw(pkg = "com.android.chrome")))
    }

    @Test
    fun ignoresGroupSummary() {
        assertNull(NotificationParser().parse(raw(summary = true)))
    }

    @Test
    fun ignoresOwnMessageAndEmptyText() {
        assertNull(NotificationParser().parse(raw(sender = null)))
        assertNull(NotificationParser().parse(raw(text = " ")))
    }

    @Test
    fun dropsRepostOfSameMessage() {
        val parser = NotificationParser()
        assertNotNull(parser.parse(raw(ts = 1000)))
        assertNull(parser.parse(raw(ts = 1000)))
        assertNull(parser.parse(raw(ts = 900)))
        assertNotNull(parser.parse(raw(ts = 2000)))
    }

    @Test
    fun dedupeIsPerConversation() {
        val parser = NotificationParser()
        assertNotNull(parser.parse(raw(key = "a", ts = 1000)))
        assertNotNull(parser.parse(raw(key = "b", ts = 1000)))
    }

    @Test
    fun ignoresOngoingStatusNotification() {
        // WhatsApp's own "sending / checking for messages" notification (found in the 2026-11-20 phone test).
        assertNull(NotificationParser().parse(raw(sender = "WhatsApp", text = "status", ongoing = true)))
    }

    @Test
    fun ongoingDoesNotBlockNextRealMessage() {
        val parser = NotificationParser()
        assertNull(parser.parse(raw(key = "k1", ts = 1000, ongoing = true)))
        assertNotNull(parser.parse(raw(key = "k1", ts = 1000)))
    }

    @Test
    fun echoOfOwnReplyIsDropped() {
        val recent = RecentReplies(now = { 0L })
        recent.record("k1", "on my way")
        assertNull(NotificationParser(recent = recent).parse(raw(key = "k1", sender = "Dana", text = "on my way", ts = 2000)))
    }

    @Test
    fun echoDoesNotBlockNextRealMessage() {
        val recent = RecentReplies(now = { 0L })
        recent.record("k1", "on my way")
        val parser = NotificationParser(recent = recent)
        assertNull(parser.parse(raw(key = "k1", text = "on my way", ts = 2000)))
        assertNotNull(parser.parse(raw(key = "k1", text = "great, see you", ts = 2000)))
    }

    // Review of #17: our "בסדר" echo is dropped once; the contact's "בסדר" right after is a real message.
    @Test
    fun contactWritingTheSameWordsAfterOurReplyIsDelivered() {
        val recent = RecentReplies(now = { 0L })
        recent.record("k1", "בסדר")
        val parser = NotificationParser(recent = recent)
        assertNull(parser.parse(raw(key = "k1", sender = "Dana", text = "בסדר", ts = 2000)))    // echo
        assertNull(parser.parse(raw(key = "k1", sender = "Dana", text = "בסדר", ts = 2000)))    // same post again: deduped
        assertNotNull(parser.parse(raw(key = "k1", sender = "Dana", text = "בסדר", ts = 3000))) // Dana's real reply
    }

    @Test
    fun ownMessageIsRecognisedByUserKeyOrName() {
        assertTrue(NotificationParser.isSelf("me", "Beni", "me", "Beni"))
        assertTrue(NotificationParser.isSelf("me", "Beni", "me", "You")) // key wins even when the names differ
        assertTrue(NotificationParser.isSelf(null, "You", null, "You"))
        assertFalse(NotificationParser.isSelf("dana", "Dana", "me", "You"))
        assertFalse(NotificationParser.isSelf(null, null, null, null))
        assertFalse(NotificationParser.isSelf(null, " ", null, " "))
    }

    @Test
    fun keepsGroupFlag() {
        assertTrue(NotificationParser().parse(raw(group = true))!!.isGroup)
    }
}
