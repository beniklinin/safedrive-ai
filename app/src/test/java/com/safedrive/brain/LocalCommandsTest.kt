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
}
