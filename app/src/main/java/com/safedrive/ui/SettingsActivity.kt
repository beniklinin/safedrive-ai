package com.safedrive.ui

import android.app.ActivityManager
import android.os.Bundle
import android.util.Log
import android.os.Process
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.safedrive.BuildConfig
import com.safedrive.system.BluetoothAccess
import com.safedrive.system.Car
import com.safedrive.system.DriveModeController
import com.safedrive.system.Feature
import com.safedrive.system.Features
import com.safedrive.system.MessageSettings
import com.safedrive.system.PermissionState
import com.safedrive.system.SettingsStore
import com.safedrive.ui.components.BodyText
import com.safedrive.ui.components.HintText
import com.safedrive.ui.components.NightCard
import com.safedrive.ui.components.NightSwitchRow
import com.safedrive.ui.components.SecondaryButton
import com.safedrive.ui.theme.Night
import com.safedrive.ui.theme.NightTheme
import androidx.compose.foundation.shape.RoundedCornerShape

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
        setContent { NightTheme {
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
        } }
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
    demo: Boolean = BuildConfig.MOCK_AI,
) {
    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text("הגדרות", style = MaterialTheme.typography.headlineLarge, color = Night.Text)

        NightCard {
            CardTitle("רכב")
            BodyText(carName?.let { "הרכב: $it" } ?: "לא נבחר רכב")
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                SecondaryButton(if (carName == null) "בחירת רכב" else "החלפת רכב", onChooseCar)
                if (carName != null) SecondaryButton("הסרת רכב", onRemoveCar)
            }
        }

        NightCard {
            CardTitle("אפליקציות הודעות פעילות")
            NightSwitchRow("WhatsApp", whatsapp, "switchWhatsapp", onWhatsapp)
            NightSwitchRow("SMS", sms, "switchSms", onSms)
        }

        NightCard {
            CardTitle("קבוצות")
            NightSwitchRow("השתקת הודעות מקבוצות", muteGroups, "switchMuteGroups", onMuteGroups)
            HintText("פעיל כברירת מחדל: הודעות מקבוצות לא מוקראות בכלל. אם תכבה, הן יוקראו, אבל לקבוצות אי אפשר לענות בקול.")
        }

        NightCard {
            CardTitle("פרטיות")
            BodyText("מה נשלח לענן?")
            HintText("• הדיבור שלך עובר לזיהוי הדיבור של Google בטלפון, וייתכן שהוא מעובד בענן של Google.")
            if (demo) {
                HintText("• מצב הדגמה: אין שרת ואין ספק AI. הבנת הבקשות וניסוח התשובות נעשים בטלפון, לפי כללים פשוטים.")
            } else {
                HintText("• מה שאמרת, כטקסט, עובר לשרת שלנו ומשם לספק ה-AI כשצריך להבין בקשה שאינה פקודה פשוטה.")
                HintText("• כשמבקשים לסכם הודעה או לנסח תשובה, הטקסט שלה ושם השולח עוברים לשרת שלנו ומשם לספק ה-AI. ההקראה עצמה נעשית בטלפון.")
                HintText("• השרת שלנו לא שומר שום הודעה ושום הקלטה.")
            }
            HintText("• בטלפון נשמרים רק הרכב שבחרת, ההגדרות, והרשומות שהכתבת (פתקים, תזכורות, משימות). הודעות שמגיעות אליך לא נשמרות.")
            if (missing.isEmpty()) {
                Text("כל ההרשאות מאושרות.  ✓", style = MaterialTheme.typography.bodyLarge, color = Night.Accent)
            }
        }
        MissingPermissionsBar(missing, onFix)

        Button(
            onClick = onWipe,
            shape = RoundedCornerShape(24.dp),
            colors = ButtonDefaults.buttonColors(containerColor = Night.Danger, contentColor = Night.Bg),
            modifier = Modifier.fillMaxWidth().heightIn(min = 64.dp).testTag("wipeButton"),
        ) { Text("מחיקת כל הנתונים", style = MaterialTheme.typography.labelLarge) }
    }
}

@Composable
fun WipeDialog(onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("למחוק את כל הנתונים?", style = MaterialTheme.typography.titleLarge) },
        text = {
            Text(
                "יימחקו הרכב, ההגדרות והרשומות שהכתבת (פתקים, תזכורות, משימות), וההרשאות שאישרת יבוטלו. מצב הנהיגה ייכבה והאפליקציה תיסגר. בפתיחה הבאה תתחיל מההתחלה.",
                style = MaterialTheme.typography.bodyLarge,
            )
        },
        confirmButton = {
            TextButton(onClick = onConfirm, modifier = Modifier.heightIn(min = 48.dp)) {
                Text("למחוק", style = MaterialTheme.typography.labelLarge, color = Night.Danger)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) {
                Text("ביטול", style = MaterialTheme.typography.labelLarge, color = Night.TextMuted)
            }
        },
    )
}

@Composable
private fun CardTitle(text: String) = Text(text, style = MaterialTheme.typography.titleMedium, color = Night.Accent)
