package com.safedrive.ui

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
}
