package com.safedrive.system

import android.view.KeyEvent.ACTION_DOWN
import android.view.KeyEvent.ACTION_UP
import android.view.KeyEvent.KEYCODE_HEADSETHOOK
import android.view.KeyEvent.KEYCODE_MEDIA_NEXT
import android.view.KeyEvent.KEYCODE_MEDIA_PAUSE
import android.view.KeyEvent.KEYCODE_MEDIA_PLAY
import android.view.KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE
import android.view.KeyEvent.KEYCODE_VOLUME_UP
import com.safedrive.system.SteeringButtonLogic.isTalkPress
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SteeringButtonLogicTest {

    @Test fun playPauseDownIsTalk() = assertTrue(isTalkPress(KEYCODE_MEDIA_PLAY_PAUSE, ACTION_DOWN, 0))

    @Test fun playPauseAndHeadsetHookAreTalk() {
        for (key in listOf(KEYCODE_MEDIA_PLAY, KEYCODE_MEDIA_PAUSE, KEYCODE_HEADSETHOOK)) {
            assertTrue(isTalkPress(key, ACTION_DOWN, 0))
        }
    }

    @Test fun keyUpIsIgnored() = assertFalse(isTalkPress(KEYCODE_MEDIA_PLAY_PAUSE, ACTION_UP, 0))

    @Test fun repeatIsIgnored() = assertFalse(isTalkPress(KEYCODE_MEDIA_PLAY_PAUSE, ACTION_DOWN, 1))

    @Test fun otherKeysAreIgnored() {
        assertFalse(isTalkPress(KEYCODE_MEDIA_NEXT, ACTION_DOWN, 0))
        assertFalse(isTalkPress(KEYCODE_VOLUME_UP, ACTION_DOWN, 0))
    }
}
