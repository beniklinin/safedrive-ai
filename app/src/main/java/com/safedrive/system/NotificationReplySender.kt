package com.safedrive.system

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.util.Log
import androidx.core.app.RemoteInput
import com.safedrive.contract.MessageSender

/** The reply action of a notification: where to send and which input carries the text. */
class ReplyTarget(val intent: PendingIntent, val remoteInputs: Array<RemoteInput>, val replyInput: RemoteInput)

/** Shared between the listener (writes) and the sender / debug panel (reads). Memory only. */
val replyRegistry = ReplyRegistry<ReplyTarget>()

private const val TAG = "SafeDriveReply"

/**
 * Sends a reply through the notification's own reply button (RemoteInput).
 * Callers must only invoke sendReply after the driver explicitly confirmed (CLAUDE.md security rules).
 */
class NotificationReplySender(
    private val context: Context,
    private val registry: ReplyRegistry<ReplyTarget> = replyRegistry,
    private val recent: RecentReplies = recentReplies,
) : MessageSender {
    override fun sendReply(id: String, text: String): Boolean {
        val entry = registry.get(id)
        if (entry == null) {
            Log.w(TAG, "sendReply: id=$id unknown or expired")
            return false
        }
        val target = entry.target
        val results = Bundle().apply { putCharSequence(target.replyInput.resultKey, text) }
        val fillIn = Intent().addFlags(Intent.FLAG_RECEIVER_FOREGROUND)
        RemoteInput.addResultsToIntent(target.remoteInputs, fillIn, results)
        return try {
            target.intent.send(context, 0, fillIn)
            recent.record(entry.notificationKey, text) // so the re-posted chat with our reply isn't a new message
            // Keep the reply action: it stays valid while the notification exists, so the driver can
            // also answer an older message of the same chat. removeByKey drops it when the notification goes.
            Log.d(TAG, "sendReply: id=$id app=${entry.app} sent")
            true
        } catch (e: PendingIntent.CanceledException) {
            registry.remove(id)
            Log.w(TAG, "sendReply: id=$id reply action no longer valid")
            false
        }
    }
}
