package com.safedrive.ui

import com.safedrive.contract.DrivePhase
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

    private fun words(text: String) = text.split(" ").filter { it.isNotBlank() }.size

    @Test fun everyPhaseLabelIsAtMostFourWords() {
        for (state in VoiceState.entries) for (phase in DrivePhase.entries) {
            val l = DriveUi.labels(state, phase)
            for (text in listOf(l.orb, l.hint, l.big)) assertTrue("$state/$phase: $text", words(text) <= 4)
        }
    }

    @Test fun aPhaseHintAndBigLineTogetherStayWithinFourWords() {
        // Beni: "לשלוח?" + "אומרים כן או לא" read as one 5-word message; the pair must fit the rule.
        for (phase in DrivePhase.entries - DrivePhase.NONE) {
            val l = DriveUi.labels(VoiceState.LISTENING, phase)
            assertTrue("$phase: ${l.big} ${l.hint}", words(l.big) + words(l.hint) <= 4)
        }
    }

    @Test fun phaseWords() {
        val confirm = DriveUi.labels(VoiceState.LISTENING, DrivePhase.CONFIRM_SEND)
        assertEquals("לשלוח?", confirm.big)
        assertEquals("כן / לא", confirm.hint)
        assertEquals("נשלח ✓", DriveUi.labels(VoiceState.SPEAKING, DrivePhase.SENT).big)
        assertEquals("אין קליטה", DriveUi.labels(VoiceState.SPEAKING, DrivePhase.NO_SIGNAL).big)
    }

    @Test fun theOrbWordFollowsTheVoiceStateNotThePhase() {
        for (state in VoiceState.entries) for (phase in DrivePhase.entries)
            assertEquals(DriveUi.labels(state).orb, DriveUi.labels(state, phase).orb)
    }

    @Test fun noPhaseMeansTodaysLabels() {
        for (state in VoiceState.entries) assertEquals(DriveUi.labels(state), DriveUi.labels(state, DrivePhase.NONE))
    }

    // ------------------------------------------------------------ 2 s hold of "נשלח ✓" / "אין קליטה"

    @Test fun sentStaysTwoSecondsEvenWhenNoneFollowsAtOnce() {
        val at = 10_000L
        assertEquals(DrivePhase.SENT, DriveUi.shownPhase(DrivePhase.NONE, DrivePhase.SENT, at, at))
        assertEquals(DrivePhase.SENT, DriveUi.shownPhase(DrivePhase.NONE, DrivePhase.SENT, at, at + 1_999))
        assertEquals(DrivePhase.NONE, DriveUi.shownPhase(DrivePhase.NONE, DrivePhase.SENT, at, at + 2_000))
    }

    @Test fun noSignalStaysTwoSecondsToo() {
        val at = 5_000L
        assertEquals(DrivePhase.NO_SIGNAL, DriveUi.shownPhase(DrivePhase.NONE, DrivePhase.NO_SIGNAL, at, at + 1_000))
        assertEquals(DrivePhase.NONE, DriveUi.shownPhase(DrivePhase.NONE, DrivePhase.NO_SIGNAL, at, at + 2_500))
    }

    @Test fun aNewPhaseReplacesAHeldOneAtOnce() {
        // A fresh "לשלוח?" is never delayed by an old "אין קליטה".
        assertEquals(DrivePhase.CONFIRM_SEND, DriveUi.shownPhase(DrivePhase.CONFIRM_SEND, DrivePhase.NO_SIGNAL, 0, 100))
        assertEquals(DrivePhase.SENT, DriveUi.shownPhase(DrivePhase.SENT, DrivePhase.SENT, 0, 0))
    }

    @Test fun onlySentAndNoSignalAreHeld() {
        assertEquals(DrivePhase.NONE, DriveUi.shownPhase(DrivePhase.NONE, null, 0, 0))
        assertEquals(DrivePhase.NONE, DriveUi.shownPhase(DrivePhase.NONE, DrivePhase.CONFIRM_SEND, 0, 0))
        assertEquals(
            setOf(DrivePhase.SENT, DrivePhase.NO_SIGNAL),
            DrivePhase.entries.filter(DriveUi::holdsOnScreen).toSet(),
        )
    }

    @Test fun stopOnlyWhileBusy() {
        assertFalse(DriveUi.stopEnabled(VoiceState.IDLE))
        assertTrue(DriveUi.stopEnabled(VoiceState.LISTENING))
        assertTrue(DriveUi.stopEnabled(VoiceState.THINKING))
        assertTrue(DriveUi.stopEnabled(VoiceState.SPEAKING))
    }

    @Test fun talkCircleOnlyStartsATurnNeverStops() {
        assertTrue(DriveUi.talkEnabled(VoiceState.IDLE))
        assertFalse(DriveUi.talkEnabled(VoiceState.LISTENING))
        assertFalse(DriveUi.talkEnabled(VoiceState.THINKING))
        assertFalse(DriveUi.talkEnabled(VoiceState.SPEAKING))
    }

    @Test fun speakingPointsToTheStopButtonNotTheCircle() {
        assertEquals("לעצירה: עצור", DriveUi.labels(VoiceState.SPEAKING).big)
    }
}
