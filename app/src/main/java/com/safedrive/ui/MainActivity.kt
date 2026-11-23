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
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.foundation.layout.heightIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.safedrive.contract.SafeDrive
import com.safedrive.contract.VoiceState
import com.safedrive.system.Feature
import com.safedrive.system.Features
import com.safedrive.system.PermissionState
import com.safedrive.system.SettingsStore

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
    private enum class Dialog { NONE, BT_EXPLAIN, BT_DENIED, CAR_PICKER, NOTIF_EXPLAIN, MIC_EXPLAIN }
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

    // Microphone: asked in the first-run wizard (OnboardingActivity). If it is still missing, a tap on
    // the talk circle explains and asks once per screen visit, so a refusal is not nagged, and the
    // missing-permissions bar offers a fix. Without it the voice treats every listen as silence.
    private var micAsked = false
    private var afterMicStep: () -> Unit = {}

    private val askMic = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        refreshPerms()
        if (granted) DriveModeService.refresh(this) // Drive Mode on → keep the microphone with the screen off
        afterMicStep()
        afterMicStep = {}
    }

    private fun hasMic() =
        ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED

    /** Explains and asks for RECORD_AUDIO if it is missing and not yet asked this visit, then runs [then]. */
    private fun withMicStep(then: () -> Unit) {
        if (hasMic() || micAsked) {
            then()
            return
        }
        afterMicStep = then
        dialog = Dialog.MIC_EXPLAIN
    }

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
        setContent {
            val drive by DriveModeController.state.collectAsState()
            val car by DriveModeController.car.collectAsState()
            Column(Modifier.fillMaxSize().background(Color(0xFF121212))) {
                MissingPermissionsBar(Features.missing(perms)) { fixing = it }
                Row(Modifier.align(Alignment.End)) {
                    // "הרשומות שלי" (#28): only when the car is stopped (SPEC 2.7).
                    TextButton(
                        onClick = { startActivity(Intent(this@MainActivity, RecordsActivity::class.java)) },
                        enabled = !drive.on,
                        modifier = Modifier.heightIn(min = 56.dp).testTag("openRecords"),
                    ) { Text(if (drive.on) "הרשומות (כשהרכב עומד)" else "הרשומות שלי", fontSize = 18.sp, color = if (drive.on) Color(0xFF616161) else Color(0xFF90CAF9)) }
                    TextButton(
                        onClick = { startActivity(Intent(this@MainActivity, SettingsActivity::class.java)) },
                        modifier = Modifier.heightIn(min = 56.dp),
                    ) { Text("הגדרות", fontSize = 18.sp, color = Color(0xFF90CAF9)) }
                }
                DriveModeCard(
                    on = drive.on,
                    carName = car?.name,
                    onToggle = { on ->
                        if (on) withNotificationStep(store) { DriveModeController.onEvent(this@MainActivity, DriveEvent.ManualOn) }
                        else DriveModeController.onEvent(this@MainActivity, DriveEvent.ManualOff)
                    },
                    onChooseCar = {
                        if (BluetoothAccess.hasPermission(this@MainActivity)) showCarPicker() else dialog = Dialog.BT_EXPLAIN
                    },
                )
                Box(Modifier.weight(1f)) {
                    DriveScreen(onTalk = {
                        DriveModeController.onUserTap(this@MainActivity) // a manual Drive Mode gets its full time again
                        withMicStep { SafeDrive.voice.startListening() }
                    })
                }
            }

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
                Dialog.MIC_EXPLAIN -> PermissionExplainDialog(
                    text = "כדי לשמוע אותך (\"כן\", \"שלח\", הכתבה), SafeDrive צריכה גישה למיקרופון. היא מקשיבה רק אחרי צפצוף, כשהיא שואלת אותך או כשלחצת על העיגול. הקול לא נשמר.",
                    confirm = "המשך",
                    onConfirm = {
                        dialog = Dialog.NONE
                        micAsked = true
                        askMic.launch(Manifest.permission.RECORD_AUDIO)
                    },
                    onDismiss = {
                        dialog = Dialog.NONE
                        micAsked = true
                        afterMicStep()
                        afterMicStep = {}
                    },
                )
            }
        }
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

/**
 * טיוטה ראשונה של מסך הנהיגה: עיגול שמשנה צבע לפי onStateChange, לחיצה בכל מקום = התחל להקשיב.
 * [onTalk] lets MainActivity ask for the microphone before the first listen.
 */
@Composable
fun DriveScreen(onTalk: () -> Unit = { SafeDrive.voice.startListening() }, onState: (VoiceState) -> Unit = {}) {
    var state by remember { mutableStateOf(VoiceState.IDLE) }

    DisposableEffect(Unit) {
        SafeDrive.voice.setStateListener { state = it; onState(it) }
        onDispose { SafeDrive.voice.setStateListener(null) }
    }

    val (color, label) = when (state) {
        VoiceState.IDLE -> Color(0xFF616161) to "ממתין"
        VoiceState.LISTENING -> Color(0xFF1E88E5) to "מקשיב..."
        VoiceState.THINKING -> Color(0xFF8E24AA) to "חושב..."
        VoiceState.SPEAKING -> Color(0xFF43A047) to "מדבר"
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF121212))
            .clickable { onTalk() },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier.size(240.dp).background(color, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Text(label, color = Color.White, fontSize = 28.sp)
        }
    }
}
