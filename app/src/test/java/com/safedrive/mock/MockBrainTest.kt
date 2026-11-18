package com.safedrive.mock

import com.safedrive.contract.IncomingMessage
import com.safedrive.contract.MessageSender
import com.safedrive.contract.SourceApp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MockBrainTest {
    private class RecordingSender : MessageSender {
        val sent = mutableListOf<Pair<String, String>>()
        override fun sendReply(id: String, text: String): Boolean {
            sent += id to text
            return true
        }
    }

    private fun msg(id: String, isGroup: Boolean) =
        IncomingMessage(id = id, sender = "Dana", text = "hi", app = SourceApp.WHATSAPP, isGroup = isGroup)

    @Test
    fun repliesToPrivateMessage() {
        val sender = RecordingSender()
        MockBrain { sender }.onMessage(msg("1", isGroup = false))
        assertEquals(listOf("1"), sender.sent.map { it.first })
    }

    @Test
    fun ignoresGroupMessage() {
        val sender = RecordingSender()
        MockBrain { sender }.onMessage(msg("2", isGroup = true))
        assertTrue(sender.sent.isEmpty())
    }
}
