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
    /** [echoPostTime]: the notification time that matched this reply, once WhatsApp re-posted it. */
    private class Sent(val key: String, val hash: Int, val at: Long, var echoPostTime: Long? = null)

    private val sent = ArrayDeque<Sent>()

    @Synchronized
    fun record(notificationKey: String, text: String) {
        purge()
        sent.addLast(Sent(notificationKey, text.trim().hashCode(), now()))
        while (sent.size > maxEntries) sent.removeFirst()
    }

    /**
     * Whether this post is WhatsApp re-posting our reply. Each recorded reply matches one post
     * ([postTime] = the message's timestamp): repeats of that same post are still the echo, but the
     * same words at another time are a real message, so a contact who answers our "בסדר" with
     * their own "בסדר" is not dropped (review of #17).
     */
    @Synchronized
    fun isEcho(notificationKey: String, text: String, postTime: Long): Boolean {
        purge()
        val hash = text.trim().hashCode()
        val mine = sent.filter { it.key == notificationKey && it.hash == hash }
        if (mine.any { it.echoPostTime == postTime }) return true // the same re-post again
        val fresh = mine.firstOrNull { it.echoPostTime == null } ?: return false
        fresh.echoPostTime = postTime
        return true
    }

    private fun purge() {
        val cutoff = now() - windowMillis
        while (sent.isNotEmpty() && sent.first().at < cutoff) sent.removeFirst()
    }
}

/** Shared between the sender (writes after a send) and the parser (reads). Memory only. */
val recentReplies = RecentReplies()
