package com.safedrive.ui

import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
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
    fun stopWorksWhileSpeaking() {
        var stops = 0
        compose.setContent {
            NightTheme { DriveModeScreen(VoiceState.SPEAKING, chip = "מחובר לרכב", onTalk = {}, onStop = { stops++ }, onExit = {}) }
        }
        compose.onNodeWithText("מדבר").assertExists()
        compose.onNodeWithTag("stopButton").assertIsEnabled().performClick()
        assertEquals(1, stops)
    }
}
