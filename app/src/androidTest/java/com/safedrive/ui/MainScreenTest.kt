package com.safedrive.ui

import androidx.compose.ui.test.assertHasNoClickAction
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.safedrive.system.Feature
import com.safedrive.system.PermissionState
import com.safedrive.ui.theme.NightTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MainScreenTest {
    @get:Rule
    val compose = createComposeRule()

    private val all = PermissionState(mic = true, notificationAccess = true, bluetooth = true, postNotifications = true)
    private val events = mutableListOf<String>()

    private fun show(carName: String? = null, perms: PermissionState = all, driveOn: Boolean = false) {
        compose.setContent {
            NightTheme {
                MainScreen(
                    driveOn = driveOn,
                    carName = carName,
                    perms = perms,
                    onToggle = { events += "toggle=$it" },
                    onOpenDrive = { events += "drive" },
                    onChooseCar = { events += "car" },
                    onFix = { events += "fix=$it" },
                    onSettings = { events += "settings" },
                    onRecords = { events += "records" },
                )
            }
        }
    }

    @Test
    fun showsLogoAndFooter() {
        show()
        compose.onNodeWithText("SafeDrive").assertExists()
        compose.onNodeWithText("שום הודעה לא נשלחת בלי אישור שלך").performScrollTo().assertExists()
    }

    @Test
    fun noCarOffersChoosing() {
        show()
        compose.onNodeWithText("לא נבחר רכב").assertExists()
        compose.onNodeWithText("בחירת רכב").performClick()
        assertEquals(listOf("car"), events)
    }

    @Test
    fun missingMicShowsRedRowWithFix() {
        show(carName = "My Car", perms = all.copy(mic = false))
        compose.onNodeWithText("My Car").assertExists()
        compose.onNodeWithText("אין הקשבה").assertExists()
        compose.onNodeWithText("לתקן").performClick()
        assertEquals(listOf("fix=${Feature.LISTEN}"), events)
    }

    @Test
    fun bluetoothRowOnlyWhenMissing() {
        show(perms = all)
        compose.onNodeWithText("אין זיהוי רכב").assertDoesNotExist()
    }

    @Test
    fun openDriveScreenAndSettings() {
        show()
        compose.onNodeWithText("פתח מסך נהיגה").performClick()
        compose.onNode(hasText("הגדרות") and hasClickAction()).performScrollTo().performClick()
        assertEquals(listOf("drive", "settings"), events)
    }

    @Test
    fun recordsCardOpensTheRecordsScreenWhenParked() {
        show()
        compose.onNode(hasText("הרשומות שלי") and hasClickAction()).performScrollTo().performClick()
        assertEquals(listOf("records"), events)
    }

    @Test
    fun recordsCardIsDimmedWhileDriving() {
        // SPEC 2.7: the records screen is for a stopped car only.
        show(driveOn = true)
        compose.onNodeWithText("כשהרכב עומד").performScrollTo().assertExists()
        compose.onNode(hasText("הרשומות שלי") and hasClickAction()).assertDoesNotExist()
    }
}
