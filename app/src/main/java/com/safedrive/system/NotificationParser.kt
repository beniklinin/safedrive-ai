package com.safedrive.system

import com.safedrive.contract.SourceApp

/** Plain fields pulled out of a StatusBarNotification, so parsing can be unit-tested without Android. */
data class RawNotification(
    val key: String,
    val packageName: String,
    val isGroupSummary: Boolean,
    val conversationTitle: String?,
    val isGroupConversation: Boolean,
    /** Sender of the newest message; null means the device owner sent it. */
    val lastSender: String?,
    val lastText: String?,
    val lastTimestamp: Long,
    /** Ongoing or foreground-service notification: app status (e.g. WhatsApp sending/syncing), never a message. */
    val isOngoing: Boolean = false,
)

/** A new incoming message accepted by the parser. Held in memory only. */
data class ParsedMessage(
    val key: String,
    val sender: String,
    val text: String,
    val app: SourceApp,
    val isGroup: Boolean,
    val timestamp: Long,
)

/**
 * Decides which notifications are new incoming messages.
 * Keeps only notification keys and timestamps (never content) to drop the reposts that
 * WhatsApp makes with the whole conversation history.
 */
class NotificationParser(
    private val maxTrackedKeys: Int = 200,
    private val recent: RecentReplies? = recentReplies,
) {
    private val lastSeen = object : LinkedHashMap<String, Long>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Long>?) = size > maxTrackedKeys
    }

    @Synchronized
    fun parse(raw: RawNotification): ParsedMessage? {
        val app = sourceApp(raw.packageName) ?: return null
        if (raw.isGroupSummary) return null
        if (raw.isOngoing) return null // before the dedupe map, so it can't hide a later real message
        val sender = raw.lastSender?.takeIf { it.isNotBlank() } ?: return null
        val text = raw.lastText?.takeIf { it.isNotBlank() } ?: return null
        // WhatsApp re-posts the chat with our own reply right after a send. Before the dedupe map,
        // so it can't hide a later real message.
        if (recent?.isEcho(raw.key, text, raw.lastTimestamp) == true) return null

        val previous = lastSeen[raw.key]
        if (previous != null && raw.lastTimestamp <= previous) return null
        lastSeen[raw.key] = raw.lastTimestamp

        return ParsedMessage(
            key = raw.key,
            sender = sender,
            text = text,
            app = app,
            isGroup = raw.isGroupConversation,
            timestamp = raw.lastTimestamp,
        )
    }

    companion object {
        private val PACKAGES = mapOf(
            "com.whatsapp" to SourceApp.WHATSAPP,
            "com.whatsapp.w4b" to SourceApp.WHATSAPP,
            "com.google.android.apps.messaging" to SourceApp.SMS,
            "com.samsung.android.messaging" to SourceApp.SMS,
        )

        fun sourceApp(packageName: String): SourceApp? = PACKAGES[packageName]

        /**
         * Whether a MessagingStyle message's person is the device owner (the style's user), e.g.
         * our own reply that WhatsApp adds to the chat notification. Same non-null key, or else the
         * same non-blank name.
         */
        fun isSelf(personKey: String?, personName: String?, userKey: String?, userName: String?): Boolean =
            (personKey != null && personKey == userKey) || (!personName.isNullOrBlank() && personName == userName)
    }
}
