package com.safedrive.ui

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.safedrive.contract.SafeDrive
import com.safedrive.contract.VoiceState
import com.safedrive.system.BluetoothAccess
import com.safedrive.system.Car
import com.safedrive.system.CarStore
import com.safedrive.system.DriveModeController
import com.safedrive.system.Feature
import com.safedrive.system.PermissionState
import com.safedrive.system.SettingsStore
import com.safedrive.ui.components.BodyText
import com.safedrive.ui.components.HintText
import com.safedrive.ui.components.NightCard
import com.safedrive.ui.components.PrimaryButton
import com.safedrive.ui.components.SecondaryButton
import com.safedrive.ui.theme.Night
import com.safedrive.ui.theme.NightTheme

/**
 * First run (SPEC 5): safety → permissions, each with its reason → car → a short voice trial.
 * Every step can be skipped; a refused permission turns off only its own feature.
 */
class OnboardingActivity : ComponentActivity() {
    private var step by mutableIntStateOf(0)
    private var perms by mutableStateOf(PermissionState(mic = false, notificationAccess = false, bluetooth = false, postNotifications = false))
    private var trial by mutableStateOf(TrialResult.WAITING)
    private var pickerDevices by mutableStateOf<List<Car>?>(null)

    private val asker = PermissionAsker(this) { feature ->
        if (feature == Feature.ONGOING_NOTIFICATION) CarStore(this).notificationPermissionAsked = true
        perms = PermissionState.current(this)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        SafeDrive.init(this)
        DriveModeController.init(this)
        setContent { NightTheme {
            val car by DriveModeController.car.collectAsState()
            OnboardingContent(
                step = step,
                perms = perms,
                carName = car?.name,
                trial = trial,
                onNext = { if (step < LAST_STEP) step++ else finishOnboarding() },
                onGrant = asker::ask,
                onChooseCar = { pickerDevices = BluetoothAccess.pairedDevices(this) },
                onTalk = { SafeDrive.voice.startListening() },
                onVoiceState = { trial = VoiceTrial.next(trial, it) },
            )
            pickerDevices?.let { devices ->
                CarPickerDialog(
                    devices = devices,
                    onPick = { picked ->
                        pickerDevices = null
                        DriveModeController.selectCar(this, picked)
                    },
                    onDismiss = { pickerDevices = null },
                )
            }
        } }
    }

    override fun onResume() {
        super.onResume()
        perms = PermissionState.current(this) // e.g. back from the notification-access settings page
    }

    private fun finishOnboarding() {
        SettingsStore(this).onboardingDone = true
        startActivity(Intent(this, MainActivity::class.java))
        finish()
    }

    companion object {
        const val LAST_STEP = 3
    }
}

/** Stateless wizard screen, so the steps can be tested without permissions or a voice. */
@Composable
fun OnboardingContent(
    step: Int,
    perms: PermissionState,
    carName: String?,
    trial: TrialResult,
    onNext: () -> Unit,
    onGrant: (Feature) -> Unit,
    onChooseCar: () -> Unit,
    onTalk: () -> Unit,
    onVoiceState: (VoiceState) -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxSize().padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        AppLogo()
        Text(
            "שלב ${step + 1} מתוך ${OnboardingActivity.LAST_STEP + 1}",
            style = MaterialTheme.typography.labelMedium,
            color = Night.Accent,
        )
        Column(
            modifier = Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            when (step) {
                0 -> SafetyStep()
                1 -> PermissionsStep(perms, onGrant)
                2 -> CarStep(perms.bluetooth, carName, onChooseCar)
                else -> VoiceStep(perms.mic, trial, onTalk, onVoiceState)
            }
        }
        val primary = when (step) {
            0 -> "הבנתי"
            OnboardingActivity.LAST_STEP -> "סיום"
            else -> "המשך"
        }
        PrimaryButton(primary, onNext, modifier = Modifier.fillMaxWidth(), height = 64.dp)
        if (step in 1 until OnboardingActivity.LAST_STEP) {
            TextButton(onClick = onNext, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                Text("דלג", style = MaterialTheme.typography.labelLarge, color = Night.TextMuted)
            }
        }
    }
}

@Composable
private fun Title(text: String) = Text(text, style = MaterialTheme.typography.headlineLarge, color = Night.Text)

@Composable
private fun SafetyStep() {
    Title("קודם כול, הכביש")
    NightCard {
        BodyText("בזמן נסיעה מסתכלים על הכביש. SafeDrive מקריאה לך הודעות ועונה בקול, כך שלא צריך לגעת בטלפון.")
        BodyText("תשובה נשלחת רק אחרי שאמרת במפורש \"שלח\" או \"כן\". שתיקה או תשובה לא ברורה = לא נשלח.")
        BodyText("המסך מציג רק מצב (מקשיב, מדבר), לא את תוכן ההודעות.")
    }
}

@Composable
private fun PermissionsStep(perms: PermissionState, onGrant: (Feature) -> Unit) {
    Title("הרשאות")
    HintText("כל הרשאה מפעילה פונקציה אחת. אם לא תאשר, רק הפונקציה הזאת תכבה. אפשר לאשר אחר כך במסך הראשי.")
    PermissionRow(Feature.READ_MESSAGES, perms.notificationAccess) { onGrant(Feature.READ_MESSAGES) }
    PermissionRow(Feature.LISTEN, perms.mic) { onGrant(Feature.LISTEN) }
    PermissionRow(Feature.CAR_DETECTION, perms.bluetooth) { onGrant(Feature.CAR_DETECTION) }
    PermissionRow(Feature.ONGOING_NOTIFICATION, perms.postNotifications) { onGrant(Feature.ONGOING_NOTIFICATION) }
}

@Composable
private fun CarStep(bluetooth: Boolean, carName: String?, onChooseCar: () -> Unit) {
    Title("הרכב שלך")
    NightCard {
        if (!bluetooth) {
            BodyText("בלי Bluetooth אי אפשר לזהות את הרכב. מפעילים את מצב הנהיגה ידנית במסך הראשי, והוא נכבה לבד אחרי שעה.")
            return@NightCard
        }
        BodyText("בחר את מכשיר ה-Bluetooth של הרכב. מצב הנהיגה יופעל לבד כשהטלפון מתחבר אליו, וייכבה כשהוא מתנתק.")
        Text(
            carName?.let { "נבחר: $it" } ?: "עוד לא נבחר רכב",
            style = MaterialTheme.typography.titleMedium,
            color = if (carName != null) Night.Accent else Night.TextMuted,
        )
        SecondaryButton(if (carName == null) "בחירת רכב" else "החלפת רכב", onChooseCar, modifier = Modifier.fillMaxWidth())
    }
}

@Composable
private fun VoiceStep(mic: Boolean, trial: TrialResult, onTalk: () -> Unit, onVoiceState: (VoiceState) -> Unit) {
    Title("ניסיון קולי")
    if (!mic) {
        NightCard { BodyText("בלי מיקרופון אי אפשר לנסות עכשיו. אפשר לאשר אותו אחר כך במסך הראשי.") }
        return
    }
    HintText("לחץ על העיגול ותגיד \"כן\". SafeDrive תענה לך בקול.")
    Box(Modifier.fillMaxWidth().height(320.dp)) { DriveScreen(onTalk = onTalk, onState = onVoiceState) }
    when (trial) {
        TrialResult.SUCCESS -> Text("עובד! שמעתי אותך.", style = MaterialTheme.typography.titleLarge, color = Night.Accent)
        TrialResult.NOT_HEARD -> BodyText("לא שמעתי. נסה שוב, קצת יותר קרוב לטלפון.")
        TrialResult.WAITING, TrialResult.LISTENING -> Unit
    }
}
