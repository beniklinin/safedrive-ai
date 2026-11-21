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
import com.safedrive.contract.SafeDrive
import com.safedrive.ui.MainActivity

private const val TAG = "SafeDriveDriveMode"

/**
 * Keeps Drive Mode alive with an ongoing notification. Holds no message content and no audio.
 * Types (see [fgsTypes] and docs/DECISIONS.md): connectedDevice when the car started it, plus
 * microphone so the voice can listen with the screen off. Android 14+ only allows the microphone
 * type while the app is in front and RECORD_AUDIO is granted, so after a background start (car,
 * sticky restart) it runs without it until [refresh] is called from the app in front.
 */
class DriveModeService : Service() {

    /** Whether the current foreground start included the microphone (or needs none, before Android 11). */
    private var hasMic = false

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

        // Steering-wheel press (spike): the system's media-key dispatch may allow the microphone type
        // from the background for a short window. Already running with it → just listen.
        val fromButton = intent?.getBooleanExtra(EXTRA_FROM_BUTTON, false) == true
        if (fromButton && hasMic) {
            Log.d(TAG, "button source=$source mic=true (already)")
            listen()
            return START_STICKY
        }

        val wantMic = micAllowed(userGesture = fromButton)
        if (!startAsForeground(source, wantMic) && !(wantMic && startAsForeground(source, mic = false))) {
            DriveModeController.onEvent(this, DriveEvent.ManualOff)
            return START_NOT_STICKY
        }
        SteeringButton.start(this)
        if (fromButton) {
            Log.d(TAG, "button source=$source mic=$hasMic")
            if (hasMic) listen() // never listen without the microphone: the voice would hear silence
        }
        return START_STICKY
    }

    override fun onDestroy() {
        SteeringButton.stop()
        hasMic = false
        super.onDestroy()
    }

    private fun listen() {
        SafeDrive.init(this)
        SafeDrive.voice.startListening()
    }

    /** Returns false if the system refused (e.g. microphone type not allowed right now). */
    private fun startAsForeground(source: DriveSource, mic: Boolean): Boolean = try {
        ServiceCompat.startForeground(this, NOTIFICATION_ID, buildNotification(mic), fgsTypes(Build.VERSION.SDK_INT, source, mic))
        hasMic = mic
        Log.d(TAG, "foreground source=$source mic=$mic")
        true
    } catch (e: Exception) {
        // SecurityException for the microphone type, ForegroundServiceStartNotAllowedException on a background restart.
        Log.w(TAG, "startForeground mic=$mic failed: ${e::class.simpleName}")
        false
    }

    /**
     * Microphone type only with RECORD_AUDIO granted and the app in front, or right after a
     * steering-wheel press ([userGesture]; the system decides, and startForeground falls back if
     * it refuses). Never asks (rule 6).
     */
    private fun micAllowed(userGesture: Boolean): Boolean {
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) return false
        if (userGesture) return true
        val info = ActivityManager.RunningAppProcessInfo()
        ActivityManager.getMyMemoryState(info)
        return info.importance <= ActivityManager.RunningAppProcessInfo.IMPORTANCE_FOREGROUND
    }

    private fun buildNotification(mic: Boolean): Notification {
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
            .apply { if (!mic) setContentText("הקש כדי להפעיל הקשבה") } // opens MainActivity → refresh()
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
        private const val EXTRA_FROM_BUTTON = "from_button"

        fun start(context: Context, source: DriveSource) {
            val intent = Intent(context, DriveModeService::class.java).putExtra(EXTRA_SOURCE, source.name)
            try {
                ContextCompat.startForegroundService(context, intent)
            } catch (e: Exception) {
                Log.w(TAG, "start failed: ${e::class.simpleName}")
            }
        }

        /** Steering-wheel press: (re)start the foreground with the microphone if allowed, then listen. */
        fun listenFromButton(context: Context) {
            val state = DriveModeController.state.value
            if (!state.on) return
            val intent = Intent(context, DriveModeService::class.java)
                .putExtra(EXTRA_SOURCE, state.source.name)
                .putExtra(EXTRA_FROM_BUTTON, true)
            try {
                ContextCompat.startForegroundService(context, intent)
            } catch (e: Exception) {
                Log.w(TAG, "button start failed: ${e::class.simpleName}")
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
