package com.safedrive.ui

import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.safedrive.system.Feature
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SettingsTest {
    @get:Rule
    val compose = createComposeRule()

    private val events = mutableListOf<String>()

    private fun show(carName: String? = "My Car", missing: List<Feature> = emptyList(), demo: Boolean = true) {
        compose.setContent {
            SettingsContent(
                carName = carName,
                whatsapp = true,
                sms = true,
                muteGroups = true,
                missing = missing,
                onChooseCar = { events += "choose" },
                onRemoveCar = { events += "remove" },
                onWhatsapp = { events += "whatsapp=$it" },
                onSms = { events += "sms=$it" },
                onMuteGroups = { events += "mute=$it" },
                onFix = { events += "fix=$it" },
                onWipe = { events += "wipe" },
                demo = demo,
            )
        }
    }

    @Test
    fun switchesReportNewValues() {
        show()
        compose.onNodeWithTag("switchSms").assertIsOn().performClick()
        compose.onNodeWithTag("switchMuteGroups").assertIsOn().performClick()
        assertEquals(listOf("sms=false", "mute=false"), events)
    }

    @Test
    fun carCanBeChangedOrRemoved() {
        show()
        compose.onNodeWithText("הרכב: My Car").assertExists()
        compose.onNodeWithText("החלפת רכב").performClick()
        compose.onNodeWithText("הסרת רכב").performClick()
        assertEquals(listOf("choose", "remove"), events)
    }

    @Test
    fun demoModeSaysThereIsNoServer() {
        show(demo = true)
        compose.onNodeWithText("אין שרת ואין ספק AI", substring = true).assertExists()
        compose.onNodeWithText("לשרת שלנו", substring = true).assertDoesNotExist()
    }

    @Test
    fun noCarHidesRemove() {
        show(carName = null)
        compose.onNodeWithText("בחירת רכב").assertExists()
        compose.onNodeWithText("הסרת רכב").assertDoesNotExist()
    }

    @Test
    fun wipeButtonAsksFirst() {
        show()
        compose.onNodeWithTag("wipeButton").performScrollTo().performClick()
        assertEquals(listOf("wipe"), events)
    }

    @Test
    fun wipeDialogExplainsThatTheAppCloses() {
        compose.setContent { WipeDialog(onConfirm = {}, onDismiss = {}) }
        compose.onNodeWithText("האפליקציה תיסגר", substring = true).assertExists()
    }

    @Test
    fun missingPermissionOffersFix() {
        show(missing = listOf(Feature.LISTEN))
        compose.onNodeWithText("לתקן").performScrollTo().performClick()
        assertEquals(listOf("fix=LISTEN"), events)
    }
}
