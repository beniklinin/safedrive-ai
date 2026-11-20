package com.safedrive.system

/**
 * Remembers which replies we just sent, so the notification WhatsApp re-posts with our own reply
 * (about 0.3 s after a send) is not taken as a new incoming message.
 * Keeps only the notification key, a hash of the text and the time, in memory, for [windowMillis].
 * Never the text itself (security rule 1).
 */
class RecentReplies(
    private val windowMillis: Long = 60_000L,
    private val maxEntries: Int = 50,
    private val now: () -> Long = System::currentTimeMillis,
) {
    private class Sent(val key: String, val hash: Int, val at: Long)

    private val sent = ArrayDeque<Sent>()

    @Synchronized
    fun record(notificationKey: String, text: String) {
        purge()
        sent.addLast(Sent(notificationKey, text.trim().hashCode(), now()))
        while (sent.size > maxEntries) sent.removeFirst()
    }

    @Synchronized
    fun isEcho(notificationKey: String, text: String): Boolean {
        purge()
        val hash = text.trim().hashCode()
        return sent.any { it.key == notificationKey && it.hash == hash }
    }

    private fun purge() {
        val cutoff = now() - windowMillis
        while (sent.isNotEmpty() && sent.first().at < cutoff) sent.removeFirst()
    }
}

/** Shared between the sender (writes after a send) and the parser (reads). Memory only. */
val recentReplies = RecentReplies()
