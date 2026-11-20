package com.safedrive.brain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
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

    // ---------------------------------------------------------------- issue #21: "לשלוח?" table (Beni)

    private fun decide(vararg utterances: String) = utterances.map { it to LocalCommands.sendDecision(it) }

    private fun assertAll(expected: SendDecision, vararg utterances: String) =
        decide(*utterances).forEach { (u, d) -> assertEquals("'$u'", expected, d) }

    @Test fun naturalApprovalsSend() {
        assertAll(SendDecision.Send, "כן", "שלח", "תשלח", "סבבה", "בטח", "יאללה", "אוקיי", "בסדר", "קדימה", "OK")
        assertAll(SendDecision.Send, "כן שלח", "יאללה תשלח", "שלח את זה בבקשה", "כן כן", "שלח.", "Send!")
    }

    @Test fun refusalsCancelEvenNextToAnApproval() {
        assertAll(SendDecision.Cancel, "לא", "עזוב", "בטל", "עצור", "די")
        assertAll(SendDecision.Cancel, "לא בסדר", "אל תשלח", "שלח לא", "לא שלח", "כן לא", "לא לשלוח")
    }

    @Test fun hesitationAndUnknownWordsAskAgainAndNeverSend() {
        assertAll(SendDecision.AskAgain, "רגע שלח", "חכה", "שנייה", "רגע", "אולי")
        assertAll(SendDecision.AskAgain, "שלח למישהו אחר", "בסדר גמור", "כן אבל", "שלח לאבא")
        assertAll(SendDecision.AskAgain, "בבקשה", "את זה") // filler alone
        assertAll(SendDecision.AskAgain, "תקריא", "נכון", "מה") // fine at "להקריא?", not approval to send
        assertEquals(SendDecision.AskAgain, LocalCommands.sendDecision(null))
        assertEquals(SendDecision.AskAgain, LocalCommands.sendDecision("  ...  "))
    }

    @Test fun changeGoesBackToDrafting() {
        assertEquals(SendDecision.Change("בעוד שעה"), LocalCommands.sendDecision("תשנה לבעוד שעה"))
        assertEquals(SendDecision.Change("תגיד שאני מאחר"), LocalCommands.sendDecision("במקום זה תגיד שאני מאחר"))
    }

    /** Issue #21 property: any utterance with a refuse, hesitation or unknown word is never SEND. */
    @Test fun propertyOnlyAllKnownApprovalWordsCanSend() {
        val approve = listOf("כן", "שלח", "תשלח", "סבבה", "בטח", "יאללה", "אוקיי", "בסדר", "קדימה", "ok", "send")
        val filler = listOf("בבקשה", "את", "זה")
        val refuse = listOf("לא", "אל", "עזוב", "בטל", "עצור", "די", "no", "stop")
        val other = listOf("רגע", "חכה", "שנייה", "אולי", "רק", "wait", "לאבא", "גמור", "אבל", "מישהו", "תקריא", "נכון", "כבר")
        val rnd = kotlin.random.Random(21)
        repeat(5_000) { seed ->
            val pools = listOf(approve, filler, refuse, other)
            val ws = List(1 + rnd.nextInt(4)) { pools[rnd.nextInt(pools.size)].let { it[rnd.nextInt(it.size)] } }
            val utterance = ws.joinToString(" ")
            val canSend = ws.all { it in approve || it in filler } && ws.any { it in approve }
            val d = LocalCommands.sendDecision(utterance)
            if (canSend) assertEquals("seed $seed '$utterance'", SendDecision.Send, d)
            else assertTrue("seed $seed '$utterance' → $d", d != SendDecision.Send)
            if (ws.any { it in refuse }) assertEquals("seed $seed '$utterance'", SendDecision.Cancel, d)
        }
    }

    // ---------------------------------------------------------------- issue #21: "להקריא?" / "לענות?"

    @Test fun offerAnswersFromTheLocalLists() {
        listOf("כן", "סבבה", "יאללה", "בטח", "אוקיי", "בסדר", "קדימה", "נכון", "תקריא", "תקריא לי", "כן בבקשה", "yes", "OK")
            .forEach { assertEquals(it, OfferAnswer.YES, LocalCommands.offerAnswer(it)) }
        listOf("לא", "עזוב", "עזבי", "אחר כך", "לא עכשיו", "אחרי זה", "אל תקריא", "דלג", "no")
            .forEach { assertEquals(it, OfferAnswer.NO, LocalCommands.offerAnswer(it)) }
        listOf("נו תקריא כבר מה הוא רוצה", "תגיד לה שאני בדרך", "", null)
            .forEach { assertNull("$it", LocalCommands.offerAnswer(it)) } // → the model / the reply instruction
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
