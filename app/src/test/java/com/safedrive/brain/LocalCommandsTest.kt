package com.safedrive.brain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LocalCommandsTest {

    @Test fun yesVariants() {
        listOf("כן", "כן.", "  כן כן ", "בטח", "יאללה", "אוקיי", "תקריא", "כן בבקשה").forEach {
            assertEquals(it, Command.Yes, LocalCommands.match(it))
        }
    }

    @Test fun sendVariants() {
        listOf("שלח", "תשלח!", "שלחי", "כן שלח", "שלח בבקשה").forEach {
            assertEquals(it, Command.Send, LocalCommands.match(it))
        }
    }

    @Test fun firstWordRuleOnlyForAnswers() {
        assertNull(LocalCommands.match("תרשום חלב"))
        assertNull(LocalCommands.match("עוד משהו"))
    }

    @Test fun noStopCancelSkipRepeat() {
        assertEquals(Command.No, LocalCommands.match("לא"))
        assertEquals(Command.No, LocalCommands.match("לא לשלוח"))
        assertEquals(Command.Stop, LocalCommands.match("עצור"))
        assertEquals(Command.Stop, LocalCommands.match("שקט!"))
        assertEquals(Command.Cancel, LocalCommands.match("תבטל"))
        assertEquals(Command.Skip, LocalCommands.match("דלג"))
        assertEquals(Command.Repeat, LocalCommands.match("תחזור על זה"))
        assertEquals(Command.Dictate, LocalCommands.match("תרשום"))
        assertEquals(Command.Dictate, LocalCommands.match("יש לי רעיון"))
    }

    @Test fun niqqudIsIgnored() {
        assertEquals(Command.Yes, LocalCommands.match("כֵּן"))
    }

    @Test fun changeExtractsInstruction() {
        assertEquals(Command.Change("בעוד שעה"), LocalCommands.match("תשנה ל בעוד שעה"))
        assertEquals(Command.Change("בעוד שעה"), LocalCommands.match("תשנה לבעוד שעה"))
        assertEquals(Command.Change("אני כבר בבית"), LocalCommands.match("תשנה את זה ל אני כבר בבית"))
    }

    @Test fun freeTextIsNotACommand() {
        assertNull(LocalCommands.match("תגיד לה שבעוד חצי שעה"))
        assertNull(LocalCommands.match("תשלח לאופק שאני מאחר בעשר דקות")) // long: not "שלח"
        assertNull(LocalCommands.match("מה חדש"))
        assertNull(LocalCommands.match(""))
        assertNull(LocalCommands.match(null))
    }

    // Review (PR #2): the send confirmation accepts only exact approval phrases.
    @Test fun confirmationNeedsAnExactApproval() {
        listOf("כן רגע", "כן אבל", "שלח רגע", "כן לא").forEach {
            assertNull(it, LocalCommands.matchConfirmation(it))
        }
        listOf("שלח", "תשלח!", "כן שלח", "שלח בבקשה").forEach {
            assertEquals(it, Command.Send, LocalCommands.matchConfirmation(it))
        }
        assertEquals(Command.Yes, LocalCommands.matchConfirmation("כן"))
        assertEquals(Command.No, LocalCommands.matchConfirmation("לא לשלוח")) // refusals stay lenient
        assertEquals(Command.Change("בעוד שעה"), LocalCommands.matchConfirmation("תשנה לבעוד שעה"))
        assertNull(LocalCommands.matchConfirmation(null))
    }

    // Issue #14 + Beni (2026-11-20): at "לשלוח?" only exact "שלח" / plain "כן" approve a send.
    @Test fun softYesWordsNeverApproveASend() {
        listOf("תקריא", "תקרא", "כן תקריא", "יאללה", "בסדר", "נכון", "אוקיי", "ok", "בטח", "קדימה", "תקריא הודעות").forEach {
            assertNull(it, LocalCommands.matchConfirmation(it))
        }
        listOf("כן", "כן כן", "כן בבקשה", "yes").forEach { assertEquals(it, Command.Yes, LocalCommands.matchConfirmation(it)) }
        listOf("שלח", "תשלח", "כן שלח", "send").forEach { assertEquals(it, Command.Send, LocalCommands.matchConfirmation(it)) }
    }

    // Issue #14: with nothing pending, the first-word rule must not turn requests into Yes / No.
    @Test fun idleUtterancesUseExactPhrasesOnly() {
        listOf("תקריא הודעות", "כן תקריא לי את ההודעות", "לא לשכוח לקנות חלב", "שלח לאמא שאני בדרך").forEach {
            assertNull(it, LocalCommands.matchIdle(it))
        }
        assertEquals(Command.Dictate, LocalCommands.matchIdle("תרשום"))
        assertEquals(Command.Stop, LocalCommands.matchIdle("עצור"))
        assertEquals(Command.Yes, LocalCommands.matchIdle("תקריא"))
        assertEquals(Command.Change("בעוד שעה"), LocalCommands.matchIdle("תשנה לבעוד שעה"))
        assertEquals(true, LocalCommands.isReadRequest("תקריא"))
        assertEquals(false, LocalCommands.isReadRequest("כן"))
    }
}
