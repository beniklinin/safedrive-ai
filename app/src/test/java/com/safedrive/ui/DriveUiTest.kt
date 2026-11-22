package com.safedrive.ui

import com.safedrive.contract.VoiceState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DriveUiTest {
    @Test fun orbWordsKeepTheExistingStateNames() {
        assertEquals("ממתין", DriveUi.labels(VoiceState.IDLE).orb)
        assertEquals("מקשיב...", DriveUi.labels(VoiceState.LISTENING).orb)
        assertEquals("חושב...", DriveUi.labels(VoiceState.THINKING).orb)
        assertEquals("מדבר", DriveUi.labels(VoiceState.SPEAKING).orb)
    }

    @Test fun everyLabelIsAtMostFourWords() {
        for (state in VoiceState.entries) {
            val l = DriveUi.labels(state)
            for (text in listOf(l.orb, l.hint, l.big)) {
                assertTrue("$state: $text", text.split(" ").size <= 4)
            }
        }
    }

    @Test fun stopOnlyWhileBusy() {
        assertFalse(DriveUi.stopEnabled(VoiceState.IDLE))
        assertTrue(DriveUi.stopEnabled(VoiceState.LISTENING))
        assertTrue(DriveUi.stopEnabled(VoiceState.THINKING))
        assertTrue(DriveUi.stopEnabled(VoiceState.SPEAKING))
    }
}
