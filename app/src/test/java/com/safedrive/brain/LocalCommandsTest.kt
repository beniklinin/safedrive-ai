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
        assertAll(SendDecision.Send, "יאללה שלח", "סבבה שלח", "שלח אחי", "כן אחי", "סבבה אחי שלח את זה") // Beni's list
    }

    @Test fun refusalsCancelEvenNextToAnApproval() {
        assertAll(SendDecision.Cancel, "לא", "עזוב", "בטל", "עצור", "די")
        assertAll(SendDecision.Cancel, "לא בסדר", "אל תשלח", "שלח לא", "לא שלח", "כן לא", "לא לשלוח", "לא יאללה")
        // Beni's review of #22: the full REFUSE list, alone and next to an approval.
        val refuse = listOf("לא", "אל", "עזוב", "עזבי", "בטל", "תבטל", "ביטול", "עצור", "תעצור", "די", "no", "cancel", "stop")
        assertAll(SendDecision.Cancel, *refuse.toTypedArray())
        assertAll(SendDecision.Cancel, *refuse.map { "שלח $it" }.toTypedArray())
        assertAll(SendDecision.Cancel, *refuse.map { "כן $it" }.toTypedArray())
        assertAll(SendDecision.Cancel, "שלח ביטול", "כן תעצור", "יאללה עזבי", "ok cancel", "send stop", "סבבה תבטל")
    }

    @Test fun hesitationAndUnknownWordsAskAgainAndNeverSend() {
        assertAll(SendDecision.AskAgain, "רגע שלח", "חכה", "שנייה", "רגע", "אולי", "תשנה", "אממ", "סבבה אבל תשנה")
        assertAll(SendDecision.AskAgain, "אחי") // filler alone
        // Beni's review of #22: the remaining hesitation spellings, alone and before an approval.
        assertAll(SendDecision.AskAgain, "חכי", "שניה", "חכי שלח", "שניה שלח", "חכה שלח", "שנייה שלח", "wait", "wait send")
        assertAll(SendDecision.AskAgain, "שלח למישהו אחר", "בסדר גמור", "כן אבל", "שלח לאבא")
        assertAll(SendDecision.AskAgain, "בבקשה", "את זה") // filler alone
        assertAll(SendDecision.AskAgain, "תקריא", "נכון", "מה") // fine at "להקריא?", not approval to send
        assertEquals(SendDecision.AskAgain, LocalCommands.sendDecision(null))
        assertEquals(SendDecision.AskAgain, LocalCommands.sendDecision("  ...  "))
    }

    @Test fun changeGoesBackToDrafting() {
        assertEquals(SendDecision.Change("בעוד שעה"), LocalCommands.sendDecision("תשנה לבעוד שעה"))
        assertEquals(SendDecision.Change("תגיד שאני מאחר"), LocalCommands.sendDecision("במקום זה תגיד שאני מאחר"))
        assertEquals(SendDecision.Change("אבא"), LocalCommands.sendDecision("תשנה לאבא")) // glued "ל" still works
        // Found by the property test (seed 3353): "לא" after the verb is a refusal, not "change to א…".
        assertEquals(SendDecision.Cancel, LocalCommands.sendDecision("תשנה לא זה"))
        assertEquals(SendDecision.Cancel, LocalCommands.sendDecision("תשנה לא"))
    }

    /** Issue #21 property: any utterance with a refuse, hesitation or unknown word is never SEND. */
    @Test fun propertyOnlyAllKnownApprovalWordsCanSend() {
        val approve = listOf("כן", "שלח", "תשלח", "סבבה", "בטח", "יאללה", "אוקיי", "בסדר", "קדימה", "ok", "send")
        val filler = listOf("בבקשה", "את", "זה")
        val refuse = listOf("לא", "אל", "עזוב", "עזבי", "בטל", "תבטל", "ביטול", "עצור", "תעצור", "די", "no", "cancel", "stop")
        val other = listOf(
            "רגע", "חכה", "חכי", "שנייה", "שניה", "אולי", "רק", "wait", "תשנה", "אממ",
            "לאבא", "גמור", "אבל", "מישהו", "תקריא", "נכון", "כבר",
        )
        val rnd = kotlin.random.Random(21)
        repeat(5_000) { seed ->
            val pools = listOf(approve, filler, refuse, other)
            val ws = List(1 + rnd.nextInt(4)) { pools[rnd.nextInt(pools.size)].let { it[rnd.nextInt(it.size)] } }
            val utterance = ws.joinToString(" ")
            val canSend = ws.all { it in approve || it in filler } && ws.any { it in approve }
            val d = LocalCommands.sendDecision(utterance)
            if (canSend) assertEquals("seed $seed '$utterance'", SendDecision.Send, d)
            else assertTrue("seed $seed '$utterance' → $d", d != SendDecision.Send)
            // Rule order (#21): "תשנה ל…" is step 2, before send/cancel, and only ever redrafts.
            if (ws.any { it in refuse } && d !is SendDecision.Change) assertEquals("seed $seed '$utterance'", SendDecision.Cancel, d)
        }
    }

    // ---------------------------------------------------------------- issue #21: "להקריא?" / "לענות?"

    // Beni's phrase list (2026-11-20).
    @Test fun readOfferPhrases() {
        listOf("כן", "סבבה", "יאללה", "בטח", "תקריא", "תקריא לי", "קדימה", "אוקיי", "בסדר", "נו", "למה לא", "יאללה תקריא")
            .forEach { assertEquals(it, OfferAnswer.YES, LocalCommands.offerAnswer(it, Question.READ)) }
        listOf("לא", "עזוב", "אחר כך", "לא עכשיו", "תעזוב", "דלג", "לא צריך", "אח\"כ")
            .forEach { assertEquals(it, OfferAnswer.NO, LocalCommands.offerAnswer(it, Question.READ)) }
        listOf("נו תקריא כבר מה הוא רוצה", "תענה", "זהו", "", null)
            .forEach { assertNull("$it", LocalCommands.offerAnswer(it, Question.READ)) } // → the model
    }

    @Test fun replyOfferPhrases() {
        listOf("כן", "סבבה", "יאללה", "בטח", "תענה", "כן תענה", "קדימה")
            .forEach { assertEquals(it, OfferAnswer.YES, LocalCommands.offerAnswer(it, Question.REPLY)) }
        listOf("לא", "עזוב", "לא צריך", "אחר כך", "זהו", "תמשיך")
            .forEach { assertEquals(it, OfferAnswer.NO, LocalCommands.offerAnswer(it, Question.REPLY)) }
        listOf("תגיד לה שאני בדרך", "תקריא", "נו")
            .forEach { assertNull(it, LocalCommands.offerAnswer(it, Question.REPLY)) } // → model / reply instruction
    }

    // Beni's must-not-send list, end to end through the rule.
    @Test fun beniMustNeverSend() {
        listOf("לא בסדר", "רגע שלח", "שלח למישהו אחר", "סבבה אבל תשנה", "לא יאללה").forEach {
            assertTrue(it, LocalCommands.sendDecision(it) != SendDecision.Send)
        }
    }

    // #28 step 4: exact phrases → ReadRecords; "מה" alone is still Repeat.
    @Test fun readRecordsPhrases() {
        listOf("מה רשמתי היום?", "מה רשמתי", "תקריא את הרשומות", "מה יש לי ברשומות", "תקריא את הפתקים")
            .forEach { assertEquals(it, Command.ReadRecords, LocalCommands.matchIdle(it)) }
        assertEquals(Command.Repeat, LocalCommands.matchIdle("מה"))
    }

    // Issue #25: exact phrases → SendDraft locally; at "לשלוח?" they are not an approval.
    @Test fun sendDraftPhrases() {
        listOf("תשלח את הטיוטה", "שלח את הטיוטה", "תשלח את הטיוטה האחרונה", "שלח את מה ששמרת", "תשלח את מה ששמרת.")
            .forEach { assertEquals(it, Command.SendDraft, LocalCommands.matchIdle(it)) }
        assertEquals(SendDecision.AskAgain, LocalCommands.sendDecision("שלח את הטיוטה")) // "טיוטה" is unknown there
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
