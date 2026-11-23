package com.safedrive.system

import android.app.Notification
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.util.Log
import androidx.core.app.NotificationCompat
import com.safedrive.contract.IncomingMessage
import com.safedrive.contract.SafeDrive
import java.util.UUID

private const val TAG = "SafeDriveListener"

/**
 * Reads WhatsApp/SMS notifications and hands new messages to the brain.
 * Message content is only passed on in memory; logs carry ids and metadata only.
 */
class SafeDriveNotificationListener : NotificationListenerService() {
    private val parser = NotificationParser()
    private val settings by lazy { SettingsStore(this) }

    override fun onCreate() {
        super.onCreate()
        SafeDrive.init(this)
    }

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        if (NotificationParser.sourceApp(sbn.packageName) == null) return
        val parsed = parser.parse(toRaw(sbn)) ?: return
        // Settings: app switched off or groups muted → dropped here, never reaches the brain.
        if (!MessageFilter.accept(parsed.app, parsed.isGroup, settings.messageSettings())) {
            Log.d(TAG, "filtered: app=${parsed.app} group=${parsed.isGroup}")
            return
        }

        val target = findReplyTarget(sbn.notification)
        val id = if (target != null) {
            replyRegistry.put(parsed.key, parsed.sender, parsed.app, parsed.isGroup, target)
        } else {
            UUID.randomUUID().toString()
        }
        Log.d(TAG, "posted: id=$id app=${parsed.app} group=${parsed.isGroup} canReply=${target != null}")

        // Listener callbacks run on the main thread.
        SafeDrive.brain.onMessage(
            IncomingMessage(
                id = id,
                sender = parsed.sender,
                text = parsed.text,
                app = parsed.app,
                isGroup = parsed.isGroup,
                timestamp = parsed.timestamp,
            ),
        )
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification) {
        replyRegistry.removeByKey(sbn.key)
    }

    private fun toRaw(sbn: StatusBarNotification): RawNotification {
        val n = sbn.notification
        val isSummary = n.flags and Notification.FLAG_GROUP_SUMMARY != 0
        val isOngoing = n.flags and (Notification.FLAG_ONGOING_EVENT or Notification.FLAG_FOREGROUND_SERVICE) != 0
        val style = NotificationCompat.MessagingStyle.extractMessagingStyleFromNotification(n)
        val last = style?.messages?.lastOrNull()
        return if (style != null && last != null) {
            RawNotification(
                key = sbn.key,
                packageName = sbn.packageName,
                isGroupSummary = isSummary,
                conversationTitle = style.conversationTitle?.toString(),
                isGroupConversation = style.isGroupConversation,
                // null = the device owner sent it (our own reply); the parser drops those.
                lastSender = last.person?.takeUnless { p ->
                    NotificationParser.isSelf(p.key, p.name?.toString(), style.user.key, style.user.name?.toString())
                }?.name?.toString(),
                lastText = last.text?.toString(),
                lastTimestamp = last.timestamp,
                isOngoing = isOngoing,
            )
        } else {
            val extras = n.extras
            RawNotification(
                key = sbn.key,
                packageName = sbn.packageName,
                isGroupSummary = isSummary,
                conversationTitle = null,
                isGroupConversation = false,
                lastSender = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString(),
                lastText = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString(),
                lastTimestamp = if (n.`when` > 0) n.`when` else sbn.postTime,
                isOngoing = isOngoing,
            )
        }
    }

    private fun findReplyTarget(n: Notification): ReplyTarget? {
        val actions = (0 until NotificationCompat.getActionCount(n)).mapNotNull { NotificationCompat.getAction(n, it) }
        val withInput = actions.filter { action ->
            action.actionIntent != null && action.remoteInputs?.any { it.allowFreeFormInput } == true
        }
        val action = withInput.firstOrNull { it.semanticAction == NotificationCompat.Action.SEMANTIC_ACTION_REPLY }
            ?: withInput.firstOrNull()
            ?: return null
        val inputs = action.remoteInputs ?: return null
        val replyInput = inputs.first { it.allowFreeFormInput }
        return ReplyTarget(action.actionIntent!!, inputs, replyInput)
    }
}
