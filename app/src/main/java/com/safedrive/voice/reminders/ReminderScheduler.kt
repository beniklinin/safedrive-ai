package com.safedrive.voice.reminders

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.safedrive.brain.records.ReminderAlarm
import com.safedrive.brain.records.ReminderNotice
import com.safedrive.brain.records.ReminderPlan
import com.safedrive.brain.records.RingGuard
import com.safedrive.system.DriveModeController
import com.safedrive.brain.records.Records
import com.safedrive.brain.records.StoredRecord
import com.safedrive.ui.MainActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private const val TAG = "SafeDriveReminders"
private const val NOTIFICATION_ID = 1
private const val EXTRA_RECORD_ID = "recordId"

/**
 * Rings dictated reminders at their time (#28 step 2, SPEC 2.7 "תזכורת: טקסט + תאריך ושעה + התראה").
 *
 * Keeps one alarm per pending reminder in sync with the records file. No exact-alarm permission.
 * Logs carry ids only. Lock screen: "תזכורת" without the text. Drive Mode: silent, no heads-up, and
 * the reminder is read aloud (#54).
 *
 * #54, two layers, each reminder rings once ([RingGuard]):
 * - an in-process timer that rings at the exact time while the process lives (Drive Mode's foreground
 *   service keeps it alive);
 * - a fallback `setWindow` alarm with [ReminderNotice.windowMs] (20% of the time left, 30 s – 10 min;
 *   Android 12+ treats under 10 minutes as best effort).
 */
object ReminderScheduler {
    private val scheduled = mutableSetOf<String>()
    private var started = false
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val timers = mutableMapOf<String, Pair<Long, Job>>()
    private val guard = RingGuard()

    /** Set by VoiceBrainInstaller: reads a reminder aloud (only while driving; see VoiceController.remind). */
    @Volatile var voice: ((String) -> Unit)? = null

    /** Call once per process (app start, boot): follows every change to the records. */
    @Synchronized
    fun start(context: Context) {
        if (started) return
        started = true
        val app = context.applicationContext
        val repo = Records.repository(app.filesDir)
        scope.launch {
            repo.records.collect { sync(app, ReminderPlan.alarms(it, System.currentTimeMillis())) }
        }
    }

    @Synchronized
    private fun sync(context: Context, alarms: List<ReminderAlarm>) {
        val am = context.getSystemService(AlarmManager::class.java) ?: return
        val wanted = alarms.associateBy { it.recordId }
        (scheduled - wanted.keys).forEach { id -> am.cancel(pending(context, id)) }
        val now = System.currentTimeMillis()
        alarms.forEach { a ->
            val window = ReminderNotice.windowMs(a.atMillis - now)
            am.setWindow(AlarmManager.RTC_WAKEUP, a.atMillis, window, pending(context, a.recordId))
        }
        syncTimers(context, wanted, now)
        scheduled.clear()
        scheduled += wanted.keys
        Log.d(TAG, "scheduled=${scheduled.size}")
    }

    /** In-process timers: one per pending reminder; a changed time restarts it, a removed one stops. */
    private fun syncTimers(context: Context, wanted: Map<String, ReminderAlarm>, now: Long) {
        (timers.keys - wanted.keys).forEach { id -> timers.remove(id)?.second?.cancel() }
        wanted.values.forEach { a ->
            val current = timers[a.recordId]
            if (current != null && current.first == a.atMillis && current.second.isActive) return@forEach
            current?.second?.cancel()
            timers[a.recordId] = a.atMillis to scope.launch {
                delay(a.atMillis - now)
                ring(context, a.recordId)
            }
        }
    }

    /**
     * Rings the reminder [recordId] once: from the timer or the alarm, whichever comes first. Looks
     * it up again (it may have been edited, deleted or ticked off meanwhile).
     */
    internal fun ring(context: Context, recordId: String) {
        val record = Records.repository(context.applicationContext.filesDir).records.value
            .firstOrNull { it.id == recordId && !it.done } ?: return
        if (!guard.firstRing(ReminderNotice.ringKey(record.id, record.time))) return
        context.getSystemService(AlarmManager::class.java)?.cancel(pending(context, record.id))
        notify(context, record)
        voice?.invoke(record.text) // spoken only while driving (VoiceController.remind)
    }

    /** Distinct per reminder through its data URI (not a hash), so two reminders never overwrite each other. */
    private fun pending(context: Context, recordId: String): PendingIntent =
        PendingIntent.getBroadcast(
            context,
            0,
            Intent(context, ReminderReceiver::class.java)
                .setData(Uri.parse(ReminderNotice.dataUri(recordId)))
                .putExtra(EXTRA_RECORD_ID, recordId),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

    /** Shows the reminder. Text = the driver's own dictation (not message content). */
    internal fun notify(context: Context, record: StoredRecord) {
        val nm = context.getSystemService(NotificationManager::class.java) ?: return
        // Drive Mode on: a quiet channel, no heads-up over the drive screen (reading the state only).
        val style = ReminderNotice.style(DriveModeController.state.value.on)
        nm.createNotificationChannel(
            NotificationChannel(
                style.channelId,
                style.channelName,
                if (style.urgent) NotificationManager.IMPORTANCE_HIGH else NotificationManager.IMPORTANCE_LOW,
            ),
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            context.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            Log.w(TAG, "notification permission missing: reminder ${record.id} stays on the records screen")
            return
        }
        val open = PendingIntent.getActivity(
            context, 0, Intent(context, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE,
        )
        // Lock screen: only "תזכורת", never the dictated text.
        val public = NotificationCompat.Builder(context, style.channelId)
            .setSmallIcon(android.R.drawable.ic_popup_reminder)
            .setContentTitle(ReminderNotice.PUBLIC_TITLE)
            .build()
        val n = NotificationCompat.Builder(context, style.channelId)
            .setSmallIcon(android.R.drawable.ic_popup_reminder)
            .setContentTitle("תזכורת")
            .setContentText(record.text)
            .setContentIntent(open)
            .setAutoCancel(true)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setPublicVersion(public)
            .setPriority(if (style.urgent) NotificationCompat.PRIORITY_HIGH else NotificationCompat.PRIORITY_LOW)
            .setSilent(style.silent)
            .build()
        // Tag = the record id: unique per reminder (an int hash could collide).
        NotificationManagerCompat.from(context).notify(record.id, NOTIFICATION_ID, n)
        Log.d(TAG, "rang ${record.id}")
    }

    internal fun recordId(intent: Intent): String? = intent.getStringExtra(EXTRA_RECORD_ID)
}

/** The alarm went off: look the reminder up (it may have been edited / deleted / done) and ring it. */
class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val id = ReminderScheduler.recordId(intent) ?: return
        ReminderScheduler.ring(context, id) // skipped if the in-process timer already rang it
    }
}

/** Alarms don't survive a reboot: re-create them from the records file. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED) ReminderScheduler.start(context)
    }
}
