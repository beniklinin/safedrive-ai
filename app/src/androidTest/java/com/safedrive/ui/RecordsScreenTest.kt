package com.safedrive.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.safedrive.brain.RecordType
import com.safedrive.brain.records.RecordsView
import com.safedrive.brain.records.StoredRecord
import com.safedrive.ui.records.DrivingBlock
import com.safedrive.ui.records.RecordsContent
import com.safedrive.ui.records.RecordsScreen
import com.safedrive.ui.theme.NightTheme
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

/** "הרשומות שלי" (#28 step 3). Runs with `./gradlew connectedAndroidTest` on a phone/emulator. */
class RecordsScreenTest {
    @get:Rule val compose = createComposeRule()

    private val today = LocalDate.of(2026, 11, 23)
    private val records = listOf(
        StoredRecord("r1", RecordType.REMINDER, "להתקשר לחשמלאי", "2026-11-24T08:00", createdAt = 3),
        StoredRecord("t1", RecordType.TASK, "חלב ולחם", null, createdAt = 2),
        StoredRecord("n1", RecordType.NOTE, "רעיון למבצע", null, createdAt = 1),
    )

    @Test fun showsGroupsTimesAndActions() {
        val toggled = mutableListOf<String>()
        val deleted = mutableListOf<String>()
        compose.setContent {
            NightTheme {
                RecordsContent(
                    sections = RecordsView.sections(records), today = today,
                    onToggleDone = { toggled += it.id }, onEdit = {}, onDelete = { deleted += it.id },
                    onCalendar = {}, onShare = {},
                )
            }
        }
        compose.onNodeWithText("תזכורות").assertIsDisplayed()
        compose.onNodeWithText("מחר 08:00").assertIsDisplayed()
        compose.onNodeWithTag("done-t1").performClick()
        compose.onNodeWithTag("delete-n1").performClick()
        assertEquals(listOf("t1"), toggled)
        assertEquals(listOf("n1"), deleted)
    }

    @Test fun emptyStateExplainsHowToAdd() {
        compose.setContent {
            NightTheme { RecordsContent(emptyList(), today, {}, {}, {}, {}, {}) }
        }
        compose.onNodeWithText("עוד אין רשומות. אפשר לומר \"תרשום\" בזמן נסיעה.").assertIsDisplayed()
    }

    @Test fun whileDrivingTheListIsHidden() {
        compose.setContent { NightTheme { DrivingBlock() } }
        compose.onNodeWithText("הרשומות זמינות כשהרכב עומד.").assertIsDisplayed()
    }

    // Beni's review of #38: a dialog shows the record's text, so Drive Mode must close it.
    private var driving by mutableStateOf(false)

    private fun showScreen() = compose.setContent {
        NightTheme {
            RecordsScreen(
                driving = driving,
                sections = RecordsView.sections(records), today = today,
                onToggleDone = {}, onSave = { _, _, _ -> }, onDelete = {}, onCalendar = {}, onShare = {},
            )
        }
    }

    @Test fun driveModeClosesAnOpenDeleteDialogForGood() {
        showScreen()
        compose.onNodeWithTag("delete-n1").performClick()
        compose.onNodeWithText("למחוק את הרשומה?").assertIsDisplayed()

        driving = true
        compose.waitForIdle()
        compose.onNodeWithText("למחוק את הרשומה?").assertDoesNotExist()
        compose.onNodeWithText("רעיון למבצע").assertDoesNotExist() // no record text anywhere
        compose.onNodeWithText("הרשומות זמינות כשהרכב עומד.").assertIsDisplayed()

        driving = false // the car stops: the list is back, the dialog is not
        compose.waitForIdle()
        compose.onNodeWithTag("recordsList").assertIsDisplayed()
        compose.onNodeWithText("למחוק את הרשומה?").assertDoesNotExist()
    }

    @Test fun driveModeClosesAnOpenEditDialogForGood() {
        showScreen()
        compose.onNodeWithTag("edit-n1").performClick()
        compose.onNodeWithTag("editText").assertIsDisplayed()

        driving = true
        compose.waitForIdle()
        compose.onNodeWithTag("editText").assertDoesNotExist()
        compose.onNodeWithText("רעיון למבצע").assertDoesNotExist()

        driving = false
        compose.waitForIdle()
        compose.onNodeWithTag("editText").assertDoesNotExist()
    }
}
