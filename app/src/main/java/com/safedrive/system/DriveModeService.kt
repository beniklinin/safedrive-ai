package com.safedrive.system

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.safedrive.ui.MainActivity

private const val TAG = "SafeDriveDriveMode"

/**
 * Keeps Drive Mode alive with an ongoing notification. Holds no message content.
 * Type: connectedDevice when the car started it, specialUse when switched on manually
 * (docs/DECISIONS.md; specialUse is replaced by microphone in the voice stage).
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

        try {
            ServiceCompat.startForeground(this, NOTIFICATION_ID, buildNotification(), serviceType(source))
        } catch (e: Exception) {
            // e.g. ForegroundServiceStartNotAllowedException on a background restart.
            Log.w(TAG, "startForeground failed: ${e::class.simpleName}")
            DriveModeController.onEvent(this, DriveEvent.ManualOff)
            return START_NOT_STICKY
        }
        return START_STICKY
    }

    private fun serviceType(source: DriveSource): Int = when {
        Build.VERSION.SDK_INT < Build.VERSION_CODES.Q -> 0
        source == DriveSource.CAR -> ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE -> ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
        else -> 0 // before Android 14 the manifest types apply
    }

    private fun buildNotification(): Notification {
        val manager = getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, "מצב נהיגה", NotificationManager.IMPORTANCE_LOW).apply {
                setSound(null, null)
                setShowBadge(false)
            },
        )
        val open = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE,
        )
        val turnOff = PendingIntent.getService(
            this, 1, Intent(this, DriveModeService::class.java).setAction(ACTION_TURN_OFF), PendingIntent.FLAG_IMMUTABLE,
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_menu_directions)
            .setContentTitle("מצב נהיגה פעיל")
            .setContentIntent(open)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .addAction(0, "כבה", turnOff)
            .build()
    }

    companion object {
        private const val CHANNEL_ID = "drive_mode"
        private const val NOTIFICATION_ID = 1001
        private const val ACTION_TURN_OFF = "com.safedrive.action.DRIVE_MODE_OFF"
        private const val EXTRA_SOURCE = "source"

        fun start(context: Context, source: DriveSource) {
            val intent = Intent(context, DriveModeService::class.java).putExtra(EXTRA_SOURCE, source.name)
            try {
                ContextCompat.startForegroundService(context, intent)
            } catch (e: Exception) {
                Log.w(TAG, "start failed: ${e::class.simpleName}")
            }
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, DriveModeService::class.java))
        }
    }
}
