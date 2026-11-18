package com.safedrive.brain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Bugs that were fixed once. When you fix a bug, add a test here named after it. */
class RegressionTest {

    /** "מה חדש" used to match "מה" as Repeat through the short-utterance rule. */
    @Test fun firstWordRule_maChadashIsNotRepeat() {
        assertNull(LocalCommands.match("מה חדש"))
    }

    /** "תרשום חלב" used to become a bare Dictate and lose the content. */
    @Test fun firstWordRule_dictateWithContentGoesToLlm() {
        assertNull(LocalCommands.match("תרשום חלב"))
    }

    @Test fun longSentenceStartingWithCommandWordIsFreeText() {
        assertNull(LocalCommands.match("תשלח לאופק שאני מאחר"))
        assertNull(LocalCommands.match("לא יודע מה לענות לו עכשיו"))
    }

    @Test fun sttPunctuationDoesNotBreakCommands() {
        assertEquals(Command.Send, LocalCommands.match("שלח."))
        assertEquals(Command.Yes, LocalCommands.match("כן!"))
        assertEquals(Command.Stop, LocalCommands.match("עצור, עצור"))
    }
}
