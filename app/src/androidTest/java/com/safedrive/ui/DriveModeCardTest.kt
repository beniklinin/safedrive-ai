package com.safedrive.ui

import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class DriveModeCardTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun showsNoCarAndTogglesOn() {
        var toggled: Boolean? = null
        compose.setContent {
            DriveModeCard(on = false, carName = null, onToggle = { toggled = it }, onChooseCar = {})
        }
        compose.onNodeWithText("לא נבחר רכב").assertExists()
        compose.onNodeWithTag("driveModeSwitch").assertIsOff().performClick()
        assertEquals(true, toggled)
    }

    @Test
    fun showsChosenCarAndChooseButton() {
        var chooseClicks = 0
        compose.setContent {
            DriveModeCard(on = true, carName = "My Car", onToggle = {}, onChooseCar = { chooseClicks++ })
        }
        compose.onNodeWithText("הרכב: My Car").assertExists()
        compose.onNodeWithText("מצב נהיגה פעיל").assertExists()
        compose.onNodeWithText("בחירת רכב").performClick()
        assertEquals(1, chooseClicks)
    }
}
