package com.safedrive.brain

import com.safedrive.contract.IncomingMessage
import com.safedrive.contract.MessageSender
import com.safedrive.contract.SourceApp

/** Records every send attempt. [succeed] = what the system part reports back. */
class TestSender(var succeed: Boolean = true) : MessageSender {
    val sent = mutableListOf<Pair<String, String>>()

    override fun sendReply(id: String, text: String): Boolean {
        sent += id to text
        return succeed
    }
}

fun message(
    id: String = "wa-1",
    sender: String = "אמא",
    text: String = "מתי אתה מגיע?",
    app: SourceApp = SourceApp.WHATSAPP,
    isGroup: Boolean = false,
    timestamp: Long = 0L,
) = IncomingMessage(id = id, sender = sender, text = text, app = app, isGroup = isGroup, timestamp = timestamp)
