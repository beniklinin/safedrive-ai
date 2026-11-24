package com.safedrive.ui

import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.safedrive.ui.theme.NightTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class DriveModeCardTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun togglesOn() {
        var toggled: Boolean? = null
        compose.setContent { NightTheme { DriveModeCard(on = false, onToggle = { toggled = it }, onOpenDrive = {}) } }
        compose.onNodeWithText("מצב נהיגה").assertExists()
        compose.onNodeWithTag("driveModeSwitch").assertIsOff().performClick()
        assertEquals(true, toggled)
    }

    @Test
    fun opensDriveScreen() {
        var opened = 0
        compose.setContent { NightTheme { DriveModeCard(on = true, onToggle = {}, onOpenDrive = { opened++ }) } }
        compose.onNodeWithText("מצב נהיגה פעיל").assertExists()
        compose.onNodeWithTag("driveModeSwitch").assertIsOn()
        compose.onNodeWithText("פתח מסך נהיגה").performClick()
        assertEquals(1, opened)
    }
}
