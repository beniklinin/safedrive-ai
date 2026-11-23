package com.safedrive.system

import android.Manifest
import android.app.ActivityManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.safedrive.ui.MainActivity
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private const val TAG = "SafeDriveDriveMode"

/**
 * Keeps Drive Mode alive with an ongoing notification. Holds no message content and no audio.
 * Types (see [fgsTypes] and docs/DECISIONS.md): connectedDevice when the car started it, plus
 * microphone so the voice can listen with the screen off. Android 14+ only allows the microphone
 * type while the app is in front and RECORD_AUDIO is granted, so after a background start (car,
 * sticky restart) it runs without it until [refresh] is called from the app in front.
 */
class DriveModeService : Service() {

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_TURN_OFF) {
            DriveModeController.onEvent(this, DriveEvent.ManualOff) // stops this service
            return START_NOT_STICKY
        }

        // intent == null: sticky restart after the process was killed; take the source from the saved state.
        DriveModeController.init(this)
        val state = DriveModeController.state.value
        if (!state.on) {
            stopSelf()
            return START_NOT_STICKY
        }
        val source = intent?.getStringExtra(EXTRA_SOURCE)
            ?.let { runCatching { DriveSource.valueOf(it) }.getOrNull() }
            ?: state.source

        val wantMic = micAllowed()
        if (!startAsForeground(source, wantMic) && !(wantMic && startAsForeground(source, mic = false))) {
            DriveModeController.onEvent(this, DriveEvent.ManualOff)
            return START_NOT_STICKY
        }
        return START_STICKY
    }

    /** Returns false if the system refused (e.g. microphone type not allowed right now). */
    private fun startAsForeground(source: DriveSource, mic: Boolean): Boolean = try {
        ServiceCompat.startForeground(this, NOTIFICATION_ID, buildNotification(this, mic), fgsTypes(Build.VERSION.SDK_INT, source, mic))
        lastMic = mic
        Log.d(TAG, "foreground source=$source mic=$mic")
        true
    } catch (e: Exception) {
        // SecurityException for the microphone type, ForegroundServiceStartNotAllowedException on a background restart.
        Log.w(TAG, "startForeground mic=$mic failed: ${e::class.simpleName}")
        false
    }

    /** Microphone type only with RECORD_AUDIO granted and the app in front. Never asks (rule 6). */
    private fun micAllowed(): Boolean {
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) return false
        val info = ActivityManager.RunningAppProcessInfo()
        ActivityManager.getMyMemoryState(info)
        return info.importance <= ActivityManager.RunningAppProcessInfo.IMPORTANCE_FOREGROUND
    }

    companion object {
        private const val CHANNEL_ID = "drive_mode"
        private const val NOTIFICATION_ID = 1001
        private const val ACTION_TURN_OFF = "com.safedrive.action.DRIVE_MODE_OFF"
        private const val EXTRA_SOURCE = "source"

        /** Whether the last foreground start included the microphone; keeps [updateNotification] in sync. */
        @Volatile private var lastMic = false

        private fun buildNotification(context: Context, mic: Boolean): Notification {
            val manager = context.getSystemService(NotificationManager::class.java)
            manager.createNotificationChannel(
                NotificationChannel(CHANNEL_ID, "מצב נהיגה", NotificationManager.IMPORTANCE_LOW).apply {
                    setSound(null, null)
                    setShowBadge(false)
                },
            )
            val open = PendingIntent.getActivity(
                context, 0, Intent(context, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE,
            )
            val turnOff = PendingIntent.getService(
                context, 1, Intent(context, DriveModeService::class.java).setAction(ACTION_TURN_OFF), PendingIntent.FLAG_IMMUTABLE,
            )
            val deadline = DriveModeController.manualDeadline()
            val lines = listOfNotNull(
                if (deadline > 0) "ייכבה לבד ב-" + SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(deadline)) else null,
                if (!mic) "הקש כדי להפעיל הקשבה" else null, // opens MainActivity → refresh()
            )
            return NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(android.R.drawable.ic_menu_directions)
                .setContentTitle("מצב נהיגה פעיל")
                .apply { if (lines.isNotEmpty()) setContentText(lines.joinToString(" · ")) }
                .setContentIntent(open)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setCategory(NotificationCompat.CATEGORY_SERVICE)
                .addAction(0, "כבה", turnOff)
                .build()
        }

        /** Re-posts the ongoing notification (e.g. a new manual deadline) without a new foreground start. */
        fun updateNotification(context: Context) {
            if (!DriveModeController.state.value.on) return
            try {
                context.getSystemService(NotificationManager::class.java)
                    .notify(NOTIFICATION_ID, buildNotification(context, lastMic))
            } catch (e: SecurityException) {
                Log.w(TAG, "notify failed: ${e::class.simpleName}") // POST_NOTIFICATIONS denied: nothing to show
            }
        }

        fun start(context: Context, source: DriveSource) {
            val intent = Intent(context, DriveModeService::class.java).putExtra(EXTRA_SOURCE, source.name)
            try {
                ContextCompat.startForegroundService(context, intent)
            } catch (e: Exception) {
                Log.w(TAG, "start failed: ${e::class.simpleName}")
            }
        }

        /** From the app in front: restarts the foreground with the microphone type if Drive Mode is on. */
        fun refresh(context: Context) {
            val state = DriveModeController.state.value
            if (state.on) start(context, state.source)
        }

        /**
         * Foreground service types for this start. CAR → connectedDevice; MANUAL → specialUse
         * (Android 14+). With [mic] (Android 11+) the microphone type is added, and for MANUAL it
         * replaces specialUse. 0 before Android 10 (types didn't exist).
         */
        internal fun fgsTypes(sdk: Int, source: DriveSource, mic: Boolean): Int {
            if (sdk < Build.VERSION_CODES.Q) return 0
            val micType = if (mic && sdk >= Build.VERSION_CODES.R) ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE else 0
            return when {
                source == DriveSource.CAR -> ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE or micType
                micType != 0 -> micType
                sdk >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE -> ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
                else -> 0 // before Android 14 the manifest types apply
            }
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, DriveModeService::class.java))
        }
    }
}
