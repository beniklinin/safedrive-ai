package com.safedrive.system

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat

/** What each permission unlocks. A missing permission turns off only its own feature (SPEC 5). */
enum class Feature {
    /** RECORD_AUDIO: hearing "yes", "send" and dictation. */
    LISTEN,

    /** Notification access (system settings): reading incoming messages. */
    READ_MESSAGES,

    /** BLUETOOTH_CONNECT (Android 12+): turning Drive Mode on when the car connects. */
    CAR_DETECTION,

    /** POST_NOTIFICATIONS (Android 13+): the ongoing Drive Mode notification with its "off" button. */
    ONGOING_NOTIFICATION,
}

/** Which permissions are granted right now. A permission that doesn't exist on this Android version counts as granted. */
data class PermissionState(
    val mic: Boolean,
    val notificationAccess: Boolean,
    val bluetooth: Boolean,
    val postNotifications: Boolean,
) {
    companion object {
        fun current(context: Context): PermissionState = PermissionState(
            mic = granted(context, Manifest.permission.RECORD_AUDIO),
            notificationAccess = NotificationAccess.isGranted(context),
            bluetooth = BluetoothAccess.hasPermission(context),
            postNotifications = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
                granted(context, Manifest.permission.POST_NOTIFICATIONS),
        )

        private fun granted(context: Context, permission: String) =
            ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED
    }
}

/** Pure: the features that are off, most important first. Unit-tested. */
object Features {
    fun missing(state: PermissionState): List<Feature> = buildList {
        if (!state.notificationAccess) add(Feature.READ_MESSAGES)
        if (!state.mic) add(Feature.LISTEN)
        if (!state.bluetooth) add(Feature.CAR_DETECTION)
        if (!state.postNotifications) add(Feature.ONGOING_NOTIFICATION)
    }
}
