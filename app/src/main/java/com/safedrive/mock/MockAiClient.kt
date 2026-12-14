package com.safedrive.mock

import com.safedrive.brain.AiClient
import com.safedrive.brain.IntentResult
import com.safedrive.brain.Intents
import com.safedrive.brain.LocalCommands
import com.safedrive.brain.OfferAnswer
import com.safedrive.brain.Question
import com.safedrive.contract.IncomingMessage
import java.time.LocalDateTime
import kotlinx.coroutines.delay

/**
 * Demo mode (`BuildConfig.MOCK_AI`): stands in for our backend with simple Hebrew rules on the phone.
 * No network, no key, no logging. Only the AI is simulated: an approved reply is really sent, so a
 * draft is always the driver's own words (or one fixed, neutral line), never invented facts.
 * The send itself is still decided only by LocalCommands.sendDecision (security rule 5).
 */
class MockAiClient(
    private val now: () -> LocalDateTime = LocalDateTime::now,
    private val delayMs: Long = 500, // long enough to see "חושב..." on the drive screen
) : AiClient {

    override suspend fun intent(utterance: String, dictation: Boolean): IntentResult {
        delay(delayMs)
        val u = utterance.trim().trimEnd('.', '?', '!').replace(spaces, " ")
        return (if (dictation) recordOrMessage(u) else command(u))
            ?: if (dictation) result(Intents.NOTE, u) else IntentResult(Intents.UNKNOWN)
    }

    override suspend fun draftReply(msg: IncomingMessage, instruction: String): String {
        delay(delayMs)
        return replyContent(instruction) ?: DEFAULT_REPLY // msg.text is never used: it can't steer the reply (rule 4)
    }

    /** The beginning of the message and how much is left: an honest stand-in for a summary. */
    override suspend fun summarize(msg: IncomingMessage): String {
        delay(delayMs)
        val words = msg.text.trim().split(spaces)
        val rest = words.size - SUMMARY_WORDS
        return if (rest <= 0) words.joinToString(" ") else "${words.take(SUMMARY_WORDS).joinToString(" ")}... ועוד $rest מילים."
    }

    override suspend fun answer(utterance: String, question: Question): OfferAnswer {
        delay(delayMs)
        val ws = LocalCommands.normalize(utterance).split(' ').filter { it.isNotEmpty() }
        val no = ws.any { it in noWords }
        val yes = ws.any { it in yesWords }
        // At "לענות?" free text is the reply itself ("לא יכול לדבר"), so every word must be known.
        if (question == Question.REPLY && !ws.all { it in noWords || it in yesWords || it in fillerWords }) return OfferAnswer.UNCLEAR
        return if (no) OfferAnswer.NO else if (yes) OfferAnswer.YES else OfferAnswer.UNCLEAR
    }

    // ---------------------------------------------------------------- intents

    private fun command(u: String): IntentResult? = when {
        draftWords.containsMatchIn(u) -> result(Intents.SEND_DRAFT)
        readRecords.containsMatchIn(u) -> result(Intents.READ_RECORDS)
        suggest.containsMatchIn(u) -> result(Intents.REPLY)
        else -> recordOrMessage(u) ?: when {
            readMessages.containsMatchIn(u) -> result(Intents.READ_MESSAGES)
            dnd.containsMatchIn(u) -> result(Intents.DND)
            replyStart.containsMatchIn(u) -> result(Intents.REPLY, replyContent(u))
            else -> null
        }
    }

    /** What a dictation can be, besides a plain note. */
    private fun recordOrMessage(u: String): IntentResult? {
        if (reminder.containsMatchIn(u)) {
            val t = MockTime.extract(reminder.replace(u, " "), now())
            return IntentResult(Intents.REMINDER, text = t.rest.ifEmpty { u }, time = t.iso, confidence = CONFIDENCE)
        }
        trip.find(u)?.let { return result(Intents.TRIP_LOG, u.removeRange(it.range).trim().ifEmpty { u }) }
        if (tripStart.containsMatchIn(u)) return result(Intents.TRIP_LOG, u)
        task.find(u)?.let { return result(Intents.TASK, u.removeRange(it.range).trim()) }
        note.find(u)?.let { return result(Intents.NOTE, stripThat(u.removeRange(it.range).trim())) }
        newMessage.find(u)?.let { m ->
            val (contact, text) = m.destructured
            return IntentResult(Intents.NEW_MESSAGE, contact, stripThat(text), confidence = CONFIDENCE)
        }
        return null
    }

    private fun result(intent: String, text: String? = null) = IntentResult(intent, text = text, confidence = CONFIDENCE)

    private companion object {
        const val CONFIDENCE = 0.9
        const val SUMMARY_WORDS = 25
        const val DEFAULT_REPLY = "אני בנהיגה, אחזור אליך כשאגיע."

        val spaces = Regex("\\s+")
        fun rx(s: String) = Regex(s, RegexOption.IGNORE_CASE)

        // "(?!\p{L})" instead of \b: \b handles Hebrew differently on the JVM and on Android.
        const val END = "(?!\\p{L})"
        const val TELL = "(?:תגיד|תגידי|תענה|תעני|תשיב|תשיבי|תכתוב|תכתבי|תשלח|תשלחי|שלח|שלחי|תודיע|תודיעי|תמסור|תמסרי)$END"
        const val PRONOUN = "(?:לו|לה|להם|להן)$END"

        val draftWords = rx("טיוטה|ששמרת|שניסחנו|\\bdraft\\b")
        val readRecords = rx("רשמתי|הכתבתי|ברשומות|(?:תקריא|תקרא).*(?:הפתקים|הרשומות|המשימות|התזכורות)|אילו תזכורות|read my notes")
        val suggest = rx("^(?:תציע|תציעי)$END|מה (?:כדאי )?לענות|תענה משהו")
        val readMessages = rx(
            "^(?:תקרא|תקריא|תקראי|תקריאי)$END|(?:מה|משהו) חדש|מי (?:כתב|שלח|חיפש)|^מה .*(?:כתב|כתבה|כתבו)$END|(?:יש|קיבלתי|הגיעו|הגיעה).*הודע(?:ה|ות)|read.*messages?",
        )
        val dnd = rx("אל (?:תפריע|תקריא)|^(?:תפסיק|בלי).*הודעות|תשתיק|מצב שקט|do not disturb")
        val replyStart = rx("^$TELL (?:$PRONOUN|ש|ל\\p{L}+ ש)|^(?:תענה|תעני|תשיב|תשיבי)$END")

        val reminder = rx("(?:^|(?<= ))(?:תזכיר|תזכירי|תזכר|תזכורת|להזכיר)$END(?: לי$END)?")
        val trip = rx("^(?:(?:תרשום|תוסיף|תכניס|רשום) )?(?:ב|ל)?יומן (?:ה)?נסיעות$END:?|^תרשום (?:ביומן )?(?=נסיעה )")
        val tripStart = rx("^(?:נסיעה|נסיעת|נסעתי)$END")
        val task = rx("^(?:(?:תוסיף|תוסיפי|הוסף|תכניס|תרשום)(?: לי)? [לב](?:רשימה|רשימת \\p{L}+|קניות|משימות)|תוסיף משימה|משימה(?: חדשה)?:?)$END")
        val note = rx("^(?:(?:תרשום|תרשמי|רשום|תכתוב|תעשה|תעשי)(?: לי)?(?: פתק| רעיון)|תרשום|תרשמי|רשום|פתק|יש לי רעיון|רעיון)$END:?")
        val newMessage = rx("^(?!תענה|תעני|תשיב)$TELL (?:הודעה )?ל(?!(?:ו|ה|הם|הן|י)$END)(\\p{L}+) (.+)$")

        val tellPrefix = rx("^$TELL(?: $PRONOUN| ל\\p{L}+(?= ש))?")

        /** Words that really begin with ש, so it isn't "that": "תגיד לה שלום", not "לום". */
        val shinWords = setOf(
            "שלום", "שבת", "שבוע", "שנה", "שעה", "שעתיים", "שמח", "שמחה", "שלך", "שלי", "שלו", "שלה", "שוב", "שקט", "שם",
            "שלוש", "שלושה", "שתי", "שתיים", "שני", "שמונה", "שבע", "שבעה", "שש", "שישה", "שמעתי", "שכחתי", "שלחתי",
            "שאלה", "שווה", "שיהיה", "שולח", "שומע", "שער", "שיפוץ", "שיחה", "שירות", "שולחן",
        )

        fun stripThat(s: String): String {
            val first = s.substringBefore(' ').trimEnd(',', '.')
            return if (first.length > 2 && first[0] == 'ש' && first !in shinWords) s.drop(1) else s
        }

        /** "תגיד לה שאני בדרך" → "אני בדרך". null when there is nothing to say (the driver wants a suggestion). */
        fun replyContent(instruction: String): String? {
            val s = instruction.trim()
            if (s.isEmpty() || suggest.containsMatchIn(s)) return null
            val told = tellPrefix.find(s) ?: return s
            return stripThat(s.removeRange(told.range).trim()).ifEmpty { null }
        }

        fun words(s: String) = s.split(' ').toSet()
        val noWords = words("לא אל עזוב עזבי תעזוב אחר אחרי כך מאוחר דלג תדלג")
        val yesWords = words("כן סבבה יאללה בטח תקריא תקרא תקריאי קדימה אוקיי אוקי בסדר נו תענה רוצה אשמח ברור מעולה טוב")
        val fillerWords = words("אני לי את זה בבקשה עכשיו אחי כבר צריך תודה")
    }
}
