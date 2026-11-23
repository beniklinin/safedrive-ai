package com.safedrive.ui

import android.Manifest
import android.annotation.SuppressLint
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import com.safedrive.system.Feature
import com.safedrive.system.NotificationAccess

/**
 * Asks for the permission behind a [Feature]. Call [ask] only after the reason was shown (security
 * rule 6). If the system no longer shows its dialog (refused twice), opens the app's settings page
 * instead. Must be created while the activity is being constructed (it registers a result launcher).
 */
class PermissionAsker(private val activity: ComponentActivity, private val onResult: (Feature) -> Unit) {
    private var pending: Pair<Feature, String>? = null

    private val launcher = activity.registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        val (feature, permission) = pending ?: return@registerForActivityResult
        pending = null
        if (!granted && !activity.shouldShowRequestPermissionRationale(permission)) openAppSettings()
        onResult(feature)
    }

    // The Bluetooth / notification permissions are only asked on Android 12+ / 13+ (checked below).
    @SuppressLint("InlinedApi")
    fun ask(feature: Feature) {
        val permission = when (feature) {
            Feature.READ_MESSAGES -> return NotificationAccess.openSettings(activity) // result: re-check in onResume
            Feature.LISTEN -> Manifest.permission.RECORD_AUDIO
            Feature.CAR_DETECTION ->
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) Manifest.permission.BLUETOOTH_CONNECT else return onResult(feature)
            Feature.ONGOING_NOTIFICATION ->
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) Manifest.permission.POST_NOTIFICATIONS else return onResult(feature)
        }
        pending = feature to permission
        launcher.launch(permission)
    }

    private fun openAppSettings() {
        activity.startActivity(
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", activity.packageName, null)),
        )
    }
}
