package com.safedrive.ui

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.hasText
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class DriveScreenTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun tapStartsListening() {
        compose.setContent { DriveScreen() }
        compose.onNodeWithText("ממתין").assertExists()

        compose.onRoot().performClick()

        // MockVoice switches to LISTENING on the main looper right after the tap.
        compose.waitUntil(timeoutMillis = 2_000) {
            compose.onAllNodes(hasText("מקשיב...")).fetchSemanticsNodes().isNotEmpty()
        }
    }
}
