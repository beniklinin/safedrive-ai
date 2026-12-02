package com.safedrive.ui

import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import android.os.SystemClock
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import com.safedrive.contract.DrivePhase
import com.safedrive.contract.SafeDrive
import com.safedrive.contract.StateListener
import com.safedrive.contract.VoiceState
import kotlinx.coroutines.delay
import com.safedrive.system.DriveModeController
import com.safedrive.system.DriveModeService
import com.safedrive.system.DriveSource
import com.safedrive.ui.theme.NightTheme

/**
 * The drive screen, opened from the main screen. Same behaviour as the talk circle had on the main
 * screen: a tap restarts a manual Drive Mode's time limit and starts listening, asking for the
 * microphone first (once per visit) if it is missing. "עצור" = the existing tap-while-busy stop;
 * "יציאה" only closes the screen, Drive Mode stays on.
 */
class DriveActivity : ComponentActivity() {
    private var voiceState by mutableStateOf(VoiceState.IDLE)
    private var showMicExplain by mutableStateOf(false)

    // Dialog phase (contract, #46): the latest one, and the last SENT / NO_SIGNAL with when it came.
    private var latestPhase by mutableStateOf(DrivePhase.NONE)
    private var heldPhase by mutableStateOf<DrivePhase?>(null)
    private var heldAt by mutableLongStateOf(0L)
    private var holdTick by mutableIntStateOf(0)

    // Microphone: moved here unchanged from MainActivity (asked in the wizard; this is the fallback).
    private var micAsked = false
    private var afterMicStep: () -> Unit = {}

    private val askMic = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) DriveModeService.refresh(this) // Drive Mode on → keep the microphone with the screen off
        afterMicStep()
        afterMicStep = {}
    }

    private fun hasMic() =
        ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED

    private fun withMicStep(then: () -> Unit) {
        if (hasMic() || micAsked) {
            then()
            return
        }
        afterMicStep = then
        showMicExplain = true
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        SafeDrive.init(this)
        DriveModeController.init(this)
        setContent {
            NightTheme {
                val drive by DriveModeController.state.collectAsState()
                DisposableEffect(Unit) {
                    SafeDrive.voice.setStateListener(object : StateListener {
                        override fun onStateChange(state: VoiceState) {
                            voiceState = state
                        }

                        override fun onPhase(phase: DrivePhase) {
                            latestPhase = phase
                            if (DriveUi.holdsOnScreen(phase)) {
                                heldPhase = phase
                                heldAt = SystemClock.elapsedRealtime()
                            }
                        }
                    })
                    onDispose { SafeDrive.voice.setStateListener(null) }
                }
                // "נשלח ✓" / "אין קליטה" stay ~2 s even if NONE follows at once; then redraw.
                LaunchedEffect(latestPhase, heldAt) {
                    val left = DriveUi.PHASE_HOLD_MS - (SystemClock.elapsedRealtime() - heldAt)
                    if (latestPhase == DrivePhase.NONE && heldPhase != null && left > 0) {
                        delay(left)
                        holdTick++
                    }
                }
                // holdTick is a key, so the end of a hold computes the phase again.
                val shownPhase = remember(latestPhase, heldPhase, heldAt, holdTick) {
                    DriveUi.shownPhase(latestPhase, heldPhase, heldAt, SystemClock.elapsedRealtime())
                }
                DriveModeScreen(
                    state = voiceState,
                    phase = shownPhase,
                    chip = when {
                        !drive.on -> "כבוי"
                        drive.source == DriveSource.CAR -> "מחובר לרכב"
                        else -> "ידני"
                    },
                    onTalk = {
                        DriveModeController.onUserTap(this) // a manual Drive Mode gets its full time again
                        withMicStep { SafeDrive.voice.startListening() }
                    },
                    onStop = { if (DriveUi.stopEnabled(voiceState)) SafeDrive.voice.startListening() },
                    onExit = { finish() },
                )
                if (showMicExplain) {
                    PermissionExplainDialog(
                        text = "כדי לשמוע אותך (\"כן\", \"שלח\", הכתבה), SafeDrive צריכה גישה למיקרופון. היא מקשיבה רק אחרי צפצוף, כשהיא שואלת אותך או כשלחצת על העיגול. הקול לא נשמר.",
                        confirm = "המשך",
                        onConfirm = {
                            showMicExplain = false
                            micAsked = true
                            askMic.launch(Manifest.permission.RECORD_AUDIO)
                        },
                        onDismiss = {
                            showMicExplain = false
                            micAsked = true
                            afterMicStep()
                            afterMicStep = {}
                        },
                    )
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        // In front now: if Drive Mode was started in the background, add the microphone type.
        DriveModeService.refresh(this)
    }
}
