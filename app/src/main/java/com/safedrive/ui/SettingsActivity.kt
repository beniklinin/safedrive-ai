package com.safedrive.ui

import android.app.ActivityManager
import android.os.Bundle
import android.util.Log
import android.os.Process
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.safedrive.system.BluetoothAccess
import com.safedrive.system.Car
import com.safedrive.system.DriveModeController
import com.safedrive.system.Feature
import com.safedrive.system.Features
import com.safedrive.system.MessageSettings
import com.safedrive.system.PermissionState
import com.safedrive.system.SettingsStore

/** Settings (SPEC 5, 7): car, active message apps, muted groups, privacy and "delete all data". */
class SettingsActivity : ComponentActivity() {
    private lateinit var store: SettingsStore
    private var whatsapp by mutableStateOf(true)
    private var sms by mutableStateOf(true)
    private var muteGroups by mutableStateOf(MessageSettings.DEFAULT.muteGroups)
    private var perms by mutableStateOf(PermissionState(mic = true, notificationAccess = true, bluetooth = true, postNotifications = true))
    private var fixing by mutableStateOf<Feature?>(null)
    private var pickerDevices by mutableStateOf<List<Car>?>(null)
    private var confirmWipe by mutableStateOf(false)
    private var pickAfterBluetooth = false

    private val asker = PermissionAsker(this) { feature ->
        perms = PermissionState.current(this)
        if (feature == Feature.CAR_DETECTION && perms.bluetooth && pickAfterBluetooth) showPicker()
        pickAfterBluetooth = false
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        DriveModeController.init(this)
        store = SettingsStore(this)
        whatsapp = store.whatsappEnabled
        sms = store.smsEnabled
        muteGroups = store.muteGroups
        setContent {
            val car by DriveModeController.car.collectAsState()
            SettingsContent(
                carName = car?.name,
                whatsapp = whatsapp,
                sms = sms,
                muteGroups = muteGroups,
                missing = Features.missing(perms),
                onChooseCar = {
                    if (perms.bluetooth) showPicker() else { pickAfterBluetooth = true; fixing = Feature.CAR_DETECTION }
                },
                onRemoveCar = { DriveModeController.clearCar(this) },
                onWhatsapp = { whatsapp = it; store.whatsappEnabled = it },
                onSms = { sms = it; store.smsEnabled = it },
                onMuteGroups = { muteGroups = it; store.muteGroups = it },
                onFix = { fixing = it },
                onWipe = { confirmWipe = true },
            )
            fixing?.let { feature ->
                PermissionExplainDialog(
                    text = featureText(feature).why,
                    confirm = "המשך",
                    onConfirm = { fixing = null; asker.ask(feature) },
                    onDismiss = { fixing = null; pickAfterBluetooth = false },
                )
            }
            pickerDevices?.let { devices ->
                CarPickerDialog(
                    devices = devices,
                    onPick = { pickerDevices = null; DriveModeController.selectCar(this, it) },
                    onDismiss = { pickerDevices = null },
                )
            }
            if (confirmWipe) {
                WipeDialog(onConfirm = { wipeAndExit() }, onDismiss = { confirmWipe = false })
            }
        }
    }

    override fun onResume() {
        super.onResume()
        perms = PermissionState.current(this)
    }

    private fun showPicker() {
        pickerDevices = BluetoothAccess.pairedDevices(this)
    }

    /** Deletes everything saved, then ends the process so nothing held in memory survives either. */
    private fun wipeAndExit() {
        DriveModeController.wipeAll(this)
        // Like "clear data" in Android settings: every file (also the partner's records.json and
        // anything added later), preferences, notifications and granted permissions; the system
        // then ends the app. No dependency on anyone's file names, no contract change.
        val cleared = runCatching { getSystemService(ActivityManager::class.java)?.clearApplicationUserData() == true }
            .getOrDefault(false)
        Log.d("SafeDriveSettings", "wipe: system=$cleared")
        if (cleared) return
        // Fallback: delete our private files ourselves, then end the process.
        filesDir.listFiles()?.forEach { it.deleteRecursively() }
        cacheDir.listFiles()?.forEach { it.deleteRecursively() }
        finishAffinity()
        Process.killProcess(Process.myPid())
    }
}

/** Stateless settings screen, so it can be tested without permissions or saved data. */
@Composable
fun SettingsContent(
    carName: String?,
    whatsapp: Boolean,
    sms: Boolean,
    muteGroups: Boolean,
    missing: List<Feature>,
    onChooseCar: () -> Unit,
    onRemoveCar: () -> Unit,
    onWhatsapp: (Boolean) -> Unit,
    onSms: (Boolean) -> Unit,
    onMuteGroups: (Boolean) -> Unit,
    onFix: (Feature) -> Unit,
    onWipe: () -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxSize().background(Color(0xFF121212)).verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("הגדרות", color = Color.White, fontSize = 28.sp)

        Section("רכב")
        Body(carName?.let { "הרכב: $it" } ?: "לא נבחר רכב")
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            OutlinedButton(onClick = onChooseCar, modifier = Modifier.heightIn(min = 56.dp)) {
                Text(if (carName == null) "בחירת רכב" else "החלפת רכב", fontSize = 18.sp)
            }
            if (carName != null) {
                OutlinedButton(onClick = onRemoveCar, modifier = Modifier.heightIn(min = 56.dp)) { Text("הסרת רכב", fontSize = 18.sp) }
            }
        }

        Section("אפליקציות הודעות פעילות")
        SwitchRow("WhatsApp", whatsapp, "switchWhatsapp", onWhatsapp)
        SwitchRow("SMS", sms, "switchSms", onSms)

        Section("קבוצות")
        SwitchRow("השתקת הודעות מקבוצות", muteGroups, "switchMuteGroups", onMuteGroups)
        Hint("פעיל כברירת מחדל: הודעות מקבוצות לא מוקראות בכלל. אם תכבה, הן יוקראו, אבל לקבוצות אי אפשר לענות בקול.")

        Section("פרטיות")
        Body("מה נשלח לענן?")
        Hint("• הדיבור שלך עובר לזיהוי הדיבור של Google בטלפון, וייתכן שהוא מעובד בענן של Google.")
        Hint("• מה שאמרת, כטקסט, עובר לשרת שלנו ומשם לספק ה-AI כשצריך להבין בקשה שאינה פקודה פשוטה.")
        Hint("• כשמבקשים לסכם הודעה או לנסח תשובה, הטקסט שלה ושם השולח עוברים לשרת שלנו ומשם לספק ה-AI. ההקראה עצמה נעשית בטלפון.")
        Hint("• השרת שלנו לא שומר שום הודעה ושום הקלטה.")
        Hint("• בטלפון נשמרים רק הרכב שבחרת, ההגדרות, והרשומות שהכתבת (פתקים, תזכורות, משימות). הודעות שמגיעות אליך לא נשמרות.")
        if (missing.isEmpty()) Hint("כל ההרשאות מאושרות.") else MissingPermissionsBar(missing, onFix)
        Button(
            onClick = onWipe,
            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFB71C1C)),
            modifier = Modifier.fillMaxWidth().heightIn(min = 76.dp).testTag("wipeButton"),
        ) { Text("מחיקת כל הנתונים", fontSize = 20.sp) }
    }
}

@Composable
fun WipeDialog(onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("למחוק את כל הנתונים?") },
        text = {
            Text(
                "יימחקו הרכב, ההגדרות והרשומות שהכתבת (פתקים, תזכורות, משימות), וההרשאות שאישרת יבוטלו. מצב הנהיגה ייכבה והאפליקציה תיסגר. בפתיחה הבאה תתחיל מההתחלה.",
                fontSize = 18.sp,
            )
        },
        confirmButton = { TextButton(onClick = onConfirm) { Text("למחוק", fontSize = 18.sp, color = Color(0xFFE57373)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("ביטול", fontSize = 18.sp) } },
    )
}

@Composable
private fun Section(text: String) = Text(text, color = Color(0xFF90CAF9), fontSize = 20.sp, modifier = Modifier.padding(top = 12.dp))

@Composable
private fun Body(text: String) = Text(text, color = Color.White, fontSize = 18.sp)

@Composable
private fun Hint(text: String) = Text(text, color = Color(0xFFB0BEC5), fontSize = 16.sp)

@Composable
private fun SwitchRow(label: String, checked: Boolean, tag: String, onChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .toggleable(value = checked, role = Role.Switch, onValueChange = onChange)
            .testTag(tag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(label, color = Color.White, fontSize = 18.sp)
        Switch(checked = checked, onCheckedChange = null)
    }
}
