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
    data object Dictate : Command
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
        add(
            Command.Dictate, "תרשום", "רשום", "תרשמי", "תעשה פתק", "פתק", "יש לי רעיון",
            "תרשום פתק", "תכתוב פתק",
        )
    }

    private val firstWordCommands = setOf(Command.Yes, Command.No, Command.Send, Command.Cancel, Command.Stop)

    // Longest first. Prefixes ending in "ל" also match when STT glues it to the next word ("תשנה לבעוד שעה").
    private val changePrefixes = listOf("תשנה את זה ל", "תשנה ל", "תשני ל", "שנה ל", "במקום זה")

    /**
     * The only answers that approve a send (security rule 5): an exact "שלח" phrase, or an exact
     * plain "כן". Softer Yes words that fit "להקריא?" ("תקריא", "יאללה", "בסדר", "נכון", "אוקיי",
     * "בטח") are NOT approval to send.
     */
    private val sendApprovals: Set<String> =
        phrases.filterValues { it == Command.Send }.keys + listOf("כן", "כן כן", "כן בבקשה", "yes").map(::normalize)

    /**
     * Stricter [match] for the send confirmation: approval only as an exact phrase from
     * [sendApprovals], so "כן רגע", "כן אבל" or "תקריא" are unclear, not a send. Refusals and
     * changes keep the lenient rules, since they never send.
     */
    fun matchConfirmation(raw: String?): Command? {
        val cmd = match(raw) ?: return null
        if (cmd != Command.Yes && cmd != Command.Send) return cmd
        val n = normalize(raw!!)
        return if (n in sendApprovals) phrases[n] else null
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
