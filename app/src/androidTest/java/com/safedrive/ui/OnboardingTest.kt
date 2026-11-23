package com.safedrive.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.safedrive.system.Feature
import com.safedrive.system.PermissionState
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class OnboardingTest {
    @get:Rule
    val compose = createComposeRule()

    private val none = PermissionState(mic = false, notificationAccess = false, bluetooth = false, postNotifications = false)

    /** Hosts the wizard with its own step counter; returns how many times it finished. */
    private fun host(perms: PermissionState = none, granted: MutableList<Feature> = mutableListOf()): () -> Int {
        var done = 0
        compose.setContent {
            var step by remember { mutableIntStateOf(0) }
            OnboardingContent(
                step = step,
                perms = perms,
                carName = null,
                trial = TrialResult.WAITING,
                onNext = { if (step < OnboardingActivity.LAST_STEP) step++ else done++ },
                onGrant = { granted += it },
                onChooseCar = {},
                onTalk = {},
                onVoiceState = {},
            )
        }
        return { done }
    }

    @Test
    fun walksThroughAllStepsAndFinishes() {
        val done = host()
        compose.onNodeWithText("קודם כול, הכביש").assertExists()
        compose.onNodeWithText("הבנתי").performClick()
        compose.onNodeWithText("הרשאות").assertExists()
        compose.onNodeWithText("דלג").performClick()
        compose.onNodeWithText("הרכב שלך").assertExists()
        compose.onNodeWithText("המשך").performClick()
        compose.onNodeWithText("ניסיון קולי").assertExists()
        // No microphone: the trial explains instead of showing the circle.
        compose.onNodeWithText("בלי מיקרופון", substring = true).assertExists()
        compose.onNodeWithText("סיום").performClick()
        assertEquals(1, done())
    }

    @Test
    fun grantButtonAsksForThatPermission() {
        val granted = mutableListOf<Feature>()
        host(granted = granted)
        compose.onNodeWithText("הבנתי").performClick()
        compose.onNodeWithText("מיקרופון").assertExists()
        compose.onAllNodesWithText("לאשר")[0].performClick()
        assertEquals(listOf(Feature.READ_MESSAGES), granted)
    }

    @Test
    fun grantedPermissionShowsCheckMark() {
        host(perms = none.copy(mic = true))
        compose.onNodeWithText("הבנתי").performClick()
        compose.onNodeWithText("מיקרופון  ✓").assertExists()
    }

    @Test
    fun missingPermissionsBarListsOnlyMissingFeatures() {
        compose.setContent { MissingPermissionsBar(listOf(Feature.LISTEN)) {} }
        compose.onNodeWithTag("missingPermissions").assertExists()
        compose.onNodeWithText("אין הקשבה (מיקרופון)").assertExists()
        compose.onNodeWithText("הודעות לא מוקראות", substring = true).assertDoesNotExist()
    }

}
