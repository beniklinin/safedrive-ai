package com.safedrive.ui

import com.safedrive.ui.records.RecordsActivity
import androidx.compose.ui.platform.testTag
import androidx.compose.foundation.layout.Row
import android.Manifest
import android.annotation.SuppressLint
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.collectAsState
import androidx.core.content.ContextCompat
import com.safedrive.system.BluetoothAccess
import com.safedrive.system.Car
import com.safedrive.system.CarStore
import com.safedrive.system.DriveEvent
import com.safedrive.system.DriveModeController
import com.safedrive.system.DriveModeService
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.safedrive.contract.SafeDrive
import com.safedrive.system.Feature
import com.safedrive.system.PermissionState
import com.safedrive.system.SettingsStore
import com.safedrive.ui.theme.NightTheme

class MainActivity : ComponentActivity() {
    /** Re-read in onResume and after every permission answer; drives the missing-permissions bar. */
    private var perms by mutableStateOf(PermissionState(mic = true, notificationAccess = true, bluetooth = true, postNotifications = true))

    /** The missing permission whose reason is showing before we ask for it (bar → "לתקן"). */
    private var fixing by mutableStateOf<Feature?>(null)

    private val asker = PermissionAsker(this) { feature ->
        refreshPerms()
        if (feature == Feature.LISTEN && perms.mic) DriveModeService.refresh(this) // keep the mic with the screen off
    }

    /** Which explanation / picker is showing. Permissions are asked only from these flows (security rule 6). */
    private enum class Dialog { NONE, BT_EXPLAIN, BT_DENIED, CAR_PICKER, NOTIF_EXPLAIN }
    private var dialog by mutableStateOf(Dialog.NONE)
    private var pairedDevices by mutableStateOf(emptyList<Car>())

    /** What to do after the notification-permission step (turn Drive Mode on, or nothing after picking a car). */
    private var afterNotificationStep: () -> Unit = {}

    private val askBluetooth = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        refreshPerms()
        if (granted) showCarPicker() else dialog = Dialog.BT_DENIED
    }

    private val askNotifications = registerForActivityResult(ActivityResultContracts.RequestPermission()) {
        // Drive Mode works either way; without the permission the ongoing notification is just hidden.
        refreshPerms()
        afterNotificationStep()
    }

    // Microphone: asked in the first-run wizard; the drive screen (DriveActivity) asks once more on
    // the first talk tap, and the status card offers a fix.

    // BLUETOOTH_CONNECT / POST_NOTIFICATIONS are only launched on Android 12+ / 13+ (see
    // BluetoothAccess.hasPermission and withNotificationStep), so the inlined constants are safe.
    @SuppressLint("InlinedApi")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (!SettingsStore(this).onboardingDone) {
            startActivity(Intent(this, OnboardingActivity::class.java))
            finish()
            return
        }
        SafeDrive.init(this)
        val store = DriveModeController.init(this)
        setContent { NightTheme {
            val drive by DriveModeController.state.collectAsState()
            val car by DriveModeController.car.collectAsState()
            MainScreen(
                driveOn = drive.on,
                carName = car?.name,
                perms = perms,
                onToggle = { on ->
                    if (on) withNotificationStep(store) { DriveModeController.onEvent(this@MainActivity, DriveEvent.ManualOn) }
                    else DriveModeController.onEvent(this@MainActivity, DriveEvent.ManualOff)
                },
                onOpenDrive = { startActivity(Intent(this@MainActivity, DriveActivity::class.java)) },
                onChooseCar = {
                    if (BluetoothAccess.hasPermission(this@MainActivity)) showCarPicker() else dialog = Dialog.BT_EXPLAIN
                },
                onFix = { fixing = it },
                onSettings = { startActivity(Intent(this@MainActivity, SettingsActivity::class.java)) },
                // "הרשומות שלי" (#28): only when the car is stopped (SPEC 2.7); MainScreen dims it while driving.
                onRecords = { startActivity(Intent(this@MainActivity, RecordsActivity::class.java)) },
            )

            fixing?.let { feature ->
                PermissionExplainDialog(
                    text = featureText(feature).why,
                    confirm = "המשך",
                    onConfirm = { fixing = null; asker.ask(feature) },
                    onDismiss = { fixing = null },
                )
            }

            when (dialog) {
                Dialog.NONE -> Unit
                Dialog.BT_EXPLAIN -> PermissionExplainDialog(
                    text = "כדי לזהות שנכנסת לרכב, SafeDrive צריכה גישה ל-Bluetooth. היא רק בודקת אם הרכב שבחרת מחובר.",
                    confirm = "המשך",
                    onConfirm = { dialog = Dialog.NONE; askBluetooth.launch(Manifest.permission.BLUETOOTH_CONNECT) },
                    onDismiss = { dialog = Dialog.NONE },
                )
                Dialog.BT_DENIED -> PermissionExplainDialog(
                    text = "בלי גישה ל-Bluetooth אפשר להפעיל את מצב הנהיגה ידנית. אפשר לאשר את הגישה בהגדרות.",
                    confirm = "להגדרות",
                    onConfirm = { dialog = Dialog.NONE; openAppSettings() },
                    onDismiss = { dialog = Dialog.NONE },
                )
                Dialog.CAR_PICKER -> CarPickerDialog(
                    devices = pairedDevices,
                    onPick = { picked ->
                        dialog = Dialog.NONE
                        DriveModeController.selectCar(this@MainActivity, picked)
                        withNotificationStep(store) {}
                    },
                    onDismiss = { dialog = Dialog.NONE },
                )
                Dialog.NOTIF_EXPLAIN -> PermissionExplainDialog(
                    text = "בזמן מצב נהיגה תוצג התראה קבועה, כדי שתמיד תדע שהוא פעיל ותוכל לכבות אותו.",
                    confirm = "המשך",
                    onConfirm = {
                        dialog = Dialog.NONE
                        store.notificationPermissionAsked = true
                        askNotifications.launch(Manifest.permission.POST_NOTIFICATIONS)
                    },
                    onDismiss = {
                        dialog = Dialog.NONE
                        store.notificationPermissionAsked = true
                        afterNotificationStep()
                    },
                )
            }
        } }
    }

    override fun onResume() {
        super.onResume()
        // Re-check after the user returns from system settings.
        refreshPerms()
        // In front now: if Drive Mode was started in the background (car, restart), add the microphone type.
        DriveModeService.refresh(this)
    }

    private fun refreshPerms() {
        perms = PermissionState.current(this)
    }

    private fun showCarPicker() {
        pairedDevices = BluetoothAccess.pairedDevices(this)
        dialog = Dialog.CAR_PICKER
    }

    /** Explains and asks for POST_NOTIFICATIONS once (Android 13+), then runs [then]. */
    private fun withNotificationStep(store: CarStore, then: () -> Unit) {
        val needed = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        if (!needed || store.notificationPermissionAsked) {
            then()
            return
        }
        afterNotificationStep = then
        dialog = Dialog.NOTIF_EXPLAIN
    }

    private fun openAppSettings() {
        startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null)))
    }
}
