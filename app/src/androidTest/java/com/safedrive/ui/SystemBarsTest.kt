package com.safedrive.ui

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.safedrive.contract.VoiceState
import com.safedrive.system.PermissionState
import com.safedrive.ui.theme.NightTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Content must stay clear of the status bar and the navigation bar. The test activity runs in the
 * app's process (targetSdk 35), so on Android 15+ it is edge-to-edge like the real screens; on older
 * versions the bars are outside the window and the checks pass trivially.
 */
@RunWith(AndroidJUnit4::class)
class SystemBarsTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private class Bars(val top: Float, val bottomEdge: Float)

    /** Status bar height and the y where the navigation bar starts, in window pixels. */
    private fun bars(): Bars {
        val decor = compose.activity.window.decorView
        val insets = ViewCompat.getRootWindowInsets(decor)
            ?.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
        return Bars(top = (insets?.top ?: 0).toFloat(), bottomEdge = (decor.height - (insets?.bottom ?: 0)).toFloat())
    }

    private fun boundsOf(text: String) = compose.onNodeWithText(text).fetchSemanticsNode().boundsInWindow

    @Test
    fun driveScreenButtonsAboveNavigationBarAndTitleBelowStatusBar() {
        compose.setContent {
            NightTheme { DriveModeScreen(state = VoiceState.IDLE, chip = "כבוי", onTalk = {}, onStop = {}, onExit = {}) }
        }
        compose.waitForIdle()
        val bars = bars()
        for (button in listOf("יציאה", "עצור")) {
            val bottom = boundsOf(button).bottom
            assertTrue("$button bottom $bottom is under the navigation bar (${bars.bottomEdge})", bottom <= bars.bottomEdge)
        }
        for (top in listOf("מצב נהיגה", "כבוי")) {
            val y = boundsOf(top).top
            assertTrue("$top top $y is under the status bar (${bars.top})", y >= bars.top)
        }
    }

    @Test
    fun mainScreenLogoBelowStatusBar() {
        compose.setContent {
            NightTheme {
                MainScreen(
                    driveOn = false,
                    carName = null,
                    perms = PermissionState(mic = true, notificationAccess = true, bluetooth = true, postNotifications = true),
                    onToggle = {}, onOpenDrive = {}, onChooseCar = {}, onFix = {}, onSettings = {},
                )
            }
        }
        compose.waitForIdle()
        val bars = bars()
        val y = boundsOf("SafeDrive").top
        assertTrue("logo top $y is under the status bar (${bars.top})", y >= bars.top)
    }
}
