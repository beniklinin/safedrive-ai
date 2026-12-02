package com.safedrive.brain

/** Short commands recognised on-device, without the LLM (spec 2.4: faster and cheaper). */
sealed interface Command {
    data object Yes : Command
    data object No : Command
    data object Send : Command
    data object Cancel : Command
    data object Stop : Command
    data object Skip : Command
    data object Repeat : Command
    data object ReadRecords : Command
    data object Dictate : Command
    data object SendDraft : Command
    data class Change(val instruction: String) : Command
}

object LocalCommands {
    // Declared before `phrases` because phrases' initializer calls normalize().
    private val niqqud = Regex("[֑-ׇ]")
    private val punctuation = Regex("[^\\p{L}\\p{N}\\s]")
    private val spaces = Regex("\\s+")

    fun normalize(s: String): String =
        s.lowercase()
            .replace(niqqud, "")
            .replace(punctuation, " ")
            .trim()
            .replace(spaces, " ")

    private val phrases: Map<String, Command> = buildMap {
        fun add(c: Command, vararg ps: String) = ps.forEach { put(normalize(it), c) }
        add(
            Command.Yes, "כן", "כן כן", "בטח", "בטח שכן", "יאללה", "אוקיי", "אוקי", "נכון",
            "קדימה", "תקריא", "תקרא", "כן תקריא", "כן תקרא", "כן בבקשה", "בסדר", "yes", "ok", "okay",
        )
        add(
            Command.Send, "שלח", "תשלח", "שלחי", "תשלחי", "לשלוח", "כן שלח", "כן תשלח",
            "כן שלחי", "כן תשלחי", "שלח בבקשה", "תשלח בבקשה", "שלחי בבקשה",
            "שלח את זה", "תשלח את זה", "send",
        )
        add(Command.No, "לא", "לא תודה", "לא עכשיו", "עזוב", "עזבי", "אל תקריא", "לא צריך", "no")
        add(Command.Cancel, "תבטל", "בטל", "ביטול", "תבטלי", "cancel")
        add(Command.Stop, "עצור", "תעצור", "עצרי", "שקט", "די", "סטופ", "מספיק", "stop")
        add(Command.Skip, "דלג", "תדלג", "הבא", "הלאה", "skip")
        add(Command.Repeat, "תחזור", "תחזור על זה", "תחזרי", "שוב", "עוד פעם", "מה", "לא שמעתי", "repeat")
        // #28 step 4: exact phrases only (anything longer goes to the intent model).
        add(Command.ReadRecords, "מה רשמתי היום", "מה רשמתי", "תקריא את הרשומות", "מה יש לי ברשומות", "תקריא את הפתקים")
        add(
            Command.Dictate, "תרשום", "רשום", "תרשמי", "תעשה פתק", "פתק", "יש לי רעיון",
            "תרשום פתק", "תכתוב פתק",
        )
        // Issue #25: exact phrases only (anything longer goes to the intent model).
        add(
            Command.SendDraft, "תשלח את הטיוטה", "שלח את הטיוטה", "תשלח את הטיוטה האחרונה",
            "שלח את הטיוטה האחרונה", "שלח את מה ששמרת", "תשלח את מה ששמרת",
        )
    }

    private val firstWordCommands = setOf(Command.Yes, Command.No, Command.Send, Command.Cancel, Command.Stop)

    // Longest first. Prefixes ending in "ל" also match when STT glues it to the next word ("תשנה לבעוד שעה").
    private val changePrefixes = listOf("תשנה את זה ל", "תשנה ל", "תשני ל", "שנה ל", "במקום זה")

    // ---------------------------------------------------------------- "לשלוח?" (issue #21)
    // A fixed local rule, never the LLM (security rules 4 and 5). Natural approvals are allowed,
    // but an utterance sends only if EVERY word is known to approve (or is filler).

    private fun words(vararg ws: String) = ws.map(::normalize).toSet()

    /** Words that approve a send. */
    private val approve = words(
        "כן", "שלח", "תשלח", "שלחי", "תשלחי", "לשלוח", "סבבה", "בטח", "יאללה", "אוקיי", "אוקי",
        "בסדר", "קדימה", "yes", "ok", "okay", "send",
    )

    /** Allowed only together with an [approve] word ("שלח את זה בבקשה"). */
    private val filler = words("בבקשה", "את", "זה", "אחי")

    /** Any of these → cancel, even next to an approval ("לא בסדר", "אל תשלח", "שלח לא"). */
    private val refuse = words(
        "לא", "אל", "עזוב", "עזבי", "בטל", "תבטל", "ביטול", "עצור", "תעצור", "די", "no", "cancel", "stop",
    )

    /**
     * The answer to "לשלוח?":
     * 1. "תשנה ל…" / "במקום זה …" → [SendDecision.Change].
     * 2. Every word in approve ∪ filler, at least one approve → [SendDecision.Send].
     * 3. Otherwise never a send: any refuse word → [SendDecision.Cancel]; else (hesitation such as
     *    "רגע שלח", unknown words such as "שלח לאבא") → [SendDecision.AskAgain].
     * Silence is handled by the caller (→ draft).
     */
    fun sendDecision(raw: String?): SendDecision {
        if (raw.isNullOrBlank()) return SendDecision.AskAgain
        (match(raw) as? Command.Change)?.let { return SendDecision.Change(it.instruction) }
        val ws = normalize(raw).split(' ').filter { it.isNotEmpty() }
        if (ws.isEmpty()) return SendDecision.AskAgain
        if (ws.all { it in approve || it in filler } && ws.any { it in approve }) return SendDecision.Send
        if (ws.any { it in refuse }) return SendDecision.Cancel
        return SendDecision.AskAgain
    }

    // ---------------------------------------------------------------- "להקריא?" / "לענות?" (issue #21)
    // Local fast path; anything else goes to the backend's `answer` task. No send involved here.

    // Beni's phrase list (2026-11-20), one list per question. "תענה" / "זהו" / "תמשיך" only make
    // sense at "לענות?", "נו" / "למה לא" at "להקריא?".
    private val offerYes: Map<Question, Set<String>> = mapOf(
        Question.READ to words(
            "כן", "סבבה", "יאללה", "בטח", "תקריא", "תקריא לי", "קדימה", "אוקיי", "בסדר", "נו", "למה לא",
            "יאללה תקריא", "תקרא", "נכון", "כן בבקשה", "כן כן", "כן תקריא", "כן תקרא", "אוקי", "yes", "ok", "okay",
        ),
        Question.REPLY to words(
            "כן", "סבבה", "יאללה", "בטח", "תענה", "כן תענה", "קדימה", "כן כן", "כן בבקשה", "yes",
        ),
    )
    private val offerNo: Map<Question, Set<String>> = mapOf(
        Question.READ to words(
            "לא", "עזוב", "אחר כך", "לא עכשיו", "תעזוב", "דלג", "לא צריך", "אח\"כ", "עזבי", "אחרי זה",
            "אל תקריא", "תדלג", "לא תודה", "no",
        ),
        Question.REPLY to words(
            "לא", "עזוב", "לא צריך", "אחר כך", "זהו", "תמשיך", "עזבי", "תעזוב", "לא תודה", "לא עכשיו", "דלג", "no",
        ),
    )

    /** YES / NO when the whole answer is a known phrase for [question]; null = ask the model. */
    fun offerAnswer(raw: String?, question: Question): OfferAnswer? {
        if (raw.isNullOrBlank()) return null
        val n = normalize(raw)
        return when (n) {
            in offerYes.getValue(question) -> OfferAnswer.YES
            in offerNo.getValue(question) -> OfferAnswer.NO
            else -> null
        }
    }

    /**
     * For a user-initiated utterance (no question pending): exact phrases and "תשנה ל..." only,
     * no first-word rule, so "תקריא הודעות" or "לא לשכוח לקנות חלב" go to the intent model
     * instead of being taken as Yes / No.
     */
    fun matchIdle(raw: String?): Command? {
        if (raw.isNullOrBlank()) return null
        val n = normalize(raw)
        phrases[n]?.let { return it }
        return match(raw) as? Command.Change
    }

    /** "תקריא" / "כן תקרא" on their own: a request to hear messages when nothing is pending. */
    fun isReadRequest(raw: String?): Boolean =
        raw != null && normalize(raw) in readWords

    private val readWords = listOf("תקריא", "תקרא", "כן תקריא", "כן תקרא").map(::normalize).toSet()

    /** Returns null when the utterance is not a known short command (free text → LLM / dialog). */
    fun match(raw: String?): Command? {
        if (raw.isNullOrBlank()) return null
        val n = normalize(raw)
        if (n.isEmpty()) return null

        phrases[n]?.let { return it }

        for (p in changePrefixes) {
            if (n.startsWith(p)) {
                // A prefix ending in "ל" may be glued to the next word ("תשנה לבעוד שעה"), but the
                // word "לא" right after the verb is a refusal, not "change to א…" (found by the
                // property test: "תשנה לא זה" must cancel at "לשלוח?", not redraft).
                if (p.endsWith("ל") && n.removePrefix(p.dropLast(1)).trim().split(' ').first() == "לא") continue
                val rest = n.removePrefix(p).trim()
                if (rest.isNotEmpty()) return Command.Change(rest)
            }
        }

        // "כן שלחי", "שלח בבקשה", "לא לשלוח": very short answers are decided by the first word.
        // Only for answer-type commands: "מה חדש" is not Repeat, "תרשום חלב" is not bare Dictate.
        val words = n.split(' ')
        if (words.size <= 2) {
            val first = phrases[words[0]]
            if (first in firstWordCommands) return first
        }

        return null
    }
}
