package com.safedrive.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.compose.ui.unit.dp
import com.safedrive.contract.DrivePhase
import com.safedrive.contract.VoiceState
import com.safedrive.ui.theme.NightTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class DriveScreenTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun tapStartsListening() {
        compose.setContent { NightTheme { DriveScreen() } }
        compose.onNodeWithText("ממתין").assertExists()

        compose.onRoot().performClick()

        // MockVoice switches to LISTENING on the main looper right after the tap.
        compose.waitUntil(timeoutMillis = 2_000) {
            compose.onAllNodes(hasText("מקשיב...")).fetchSemanticsNodes().isNotEmpty()
        }
    }

    @Test
    fun stopIsDisabledWhileIdleAndExitCloses() {
        var exits = 0
        var taps = 0
        compose.setContent {
            NightTheme { DriveModeScreen(VoiceState.IDLE, chip = "ידני", onTalk = { taps++ }, onStop = {}, onExit = { exits++ }) }
        }
        compose.onNodeWithText("ידני").assertExists()
        compose.onNodeWithText("לחץ כדי לדבר").assertExists()
        compose.onNodeWithTag("stopButton").assertIsNotEnabled()
        compose.onNodeWithTag("exitButton").performClick()
        compose.onNodeWithTag("talkArea").performClick()
        assertEquals(1, exits)
        assertEquals(1, taps)
    }

    @Test
    fun talkTapDoesNothingDuringAConversation() {
        var state by mutableStateOf(VoiceState.LISTENING)
        var taps = 0
        var stops = 0
        compose.setContent {
            NightTheme { DriveModeScreen(state, chip = "ידני", onTalk = { taps++ }, onStop = { stops++ }, onExit = {}) }
        }
        for (busy in listOf(VoiceState.LISTENING, VoiceState.THINKING, VoiceState.SPEAKING)) {
            state = busy
            compose.waitForIdle()
            compose.onNodeWithTag("talkArea").performClick()
            compose.onNodeWithTag("stopButton").performClick()
        }
        assertEquals(0, taps) // a mid-conversation tap never reaches startListening
        assertEquals(3, stops) // only "עצור" stops
    }

    @Test
    fun stopWorksWhileSpeaking() {
        var stops = 0
        compose.setContent {
            NightTheme { DriveModeScreen(VoiceState.SPEAKING, chip = "מחובר לרכב", onTalk = {}, onStop = { stops++ }, onExit = {}) }
        }
        compose.onNodeWithText("מדבר").assertExists()
        compose.onNodeWithTag("stopButton").assertIsEnabled().performClick()
        assertEquals(1, stops)
    }

    @Test
    fun confirmSendShowsTheQuestionAndNoSendButton() {
        compose.setContent {
            NightTheme {
                DriveModeScreen(VoiceState.LISTENING, chip = "ידני", onTalk = {}, onStop = {}, onExit = {}, phase = DrivePhase.CONFIRM_SEND)
            }
        }
        compose.onNodeWithText("לשלוח?").assertExists()
        compose.onNodeWithText("כן / לא").assertExists()
        compose.onNodeWithText("מקשיב...").assertExists() // the orb still follows the voice state
        compose.onNodeWithText("שלח").assertDoesNotExist() // approval stays voice-only (rule 5)
    }

    @Test
    fun sentAndNoSignalWords() {
        var phase by mutableStateOf(DrivePhase.SENT)
        compose.setContent {
            NightTheme { DriveModeScreen(VoiceState.SPEAKING, chip = "ידני", onTalk = {}, onStop = {}, onExit = {}, phase = phase) }
        }
        compose.onNodeWithText("נשלח ✓").assertExists()
        phase = DrivePhase.NO_SIGNAL
        compose.onNodeWithText("אין קליטה").assertExists()
    }

    @Test
    fun buttonsAreAtLeast76dpTall() {
        compose.setContent {
            NightTheme { DriveModeScreen(VoiceState.SPEAKING, chip = "ידני", onTalk = {}, onStop = {}, onExit = {}) }
        }
        compose.onNodeWithTag("stopButton").assertHeightIsAtLeast(76.dp) // SPEC 5
        compose.onNodeWithTag("exitButton").assertHeightIsAtLeast(76.dp)
    }
}
