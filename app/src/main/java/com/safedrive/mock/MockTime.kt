package com.safedrive.mock

import java.time.DayOfWeek
import java.time.LocalDateTime
import java.time.LocalTime

/** Common spoken Hebrew times for [MockAiClient]. Same defaults as the backend prompt (backend/src/ai.ts). */
internal object MockTime {
    /** [iso] = local date-time such as 2026-11-14T08:00, or null; [rest] = the text without the time words. */
    data class Found(val iso: String?, val rest: String)

    private const val START = "(?<![\\p{L}\\p{N}])"
    private const val END = "(?![\\p{L}\\p{N}])"

    private val units = mapOf(
        "אחת" to 1, "שתיים" to 2, "שתי" to 2, "שלוש" to 3, "ארבע" to 4, "חמש" to 5, "שש" to 6, "שבע" to 7,
        "שמונה" to 8, "תשע" to 9, "עשר" to 10, "אחת עשרה" to 11, "שתים עשרה" to 12, "שתיים עשרה" to 12,
        "חמש עשרה" to 15, "עשרים" to 20, "שלושים" to 30, "ארבעים" to 40, "חמישים" to 50,
    )
    private val number = "(\\d{1,2}|" + units.keys.sortedByDescending { it.length }.joinToString("|") + ")"
    private fun value(s: String): Int = s.toIntOrNull() ?: units.getValue(s)

    private val halfHour = Regex("${START}ב?עוד חצי שעה$END")
    private val quarterHour = Regex("${START}ב?עוד רבע שעה$END")
    private val twoHours = Regex("${START}ב?עוד שעתיים(?: ו(חצי|רבע))?$END")
    private val oneHour = Regex("${START}ב?עוד שעה(?: ו(חצי|רבע))?$END")
    private val inMinutes = Regex("${START}ב?עוד $number דקות$END")
    private val inHours = Regex("${START}ב?עוד $number שעות$END")

    private val weekdays = mapOf(
        "ראשון" to DayOfWeek.SUNDAY, "שני" to DayOfWeek.MONDAY, "שלישי" to DayOfWeek.TUESDAY, "רביעי" to DayOfWeek.WEDNESDAY,
        "חמישי" to DayOfWeek.THURSDAY, "שישי" to DayOfWeek.FRIDAY, "שבת" to DayOfWeek.SATURDAY,
    )
    private val day = Regex("$START(?:ל|ב)?(היום|מחרתיים|מחר)$END")
    private val weekday = Regex("$START(?:[בל]?יום (ראשון|שני|שלישי|רביעי|חמישי|שישי|שבת)|ב(חמישי|שישי|שבת))(?: הבא)?$END")
    private val part = Regex("$START(אחרי? הצהריי?ם|בבוקר|בצהריי?ם|בערב|הערב|בלילה|הלילה)$END")
    private val clock = Regex("$START(?:בשעה |ב-? ?|ל-? ?)$number(?::(\\d{2}))?(?: ו(חצי|רבע))?$END(?! (?:דקות|שעות|שקל))")

    fun extract(text: String, now: LocalDateTime): Found {
        relative(text, now)?.let { return it }

        var rest = text
        fun take(r: Regex): MatchResult? = r.find(rest)?.also { rest = rest.removeRange(it.range) }

        val dayWord = take(day)?.groupValues?.get(1)
        val week = if (dayWord == null) take(weekday)?.let { it.groupValues[1] + it.groupValues[2] } else null
        val partWord = take(part)?.value
        val at = take(clock)
        if (dayWord == null && week == null && partWord == null && at == null) return Found(null, tidy(text))

        val date = when {
            dayWord == "מחר" -> now.toLocalDate().plusDays(1)
            dayWord == "מחרתיים" -> now.toLocalDate().plusDays(2)
            week != null -> generateSequence(now.toLocalDate().plusDays(1)) { it.plusDays(1) }.first { it.dayOfWeek == weekdays.getValue(week) }
            else -> now.toLocalDate()
        }
        val afternoon = partWord != null && partWord.startsWith("אחר")
        val noon = partWord?.startsWith("בצהר") == true
        val evening = partWord?.endsWith("ערב") == true
        val night = partWord?.endsWith("לילה") == true

        val time: LocalTime
        var nextDay = false
        if (at != null) {
            var h = value(at.groupValues[1])
            val m = at.groupValues[2].toIntOrNull() ?: extra(at.groupValues[3])
            if (h > 23 || m > 59) return Found(null, tidy(text))
            when {
                (afternoon || evening) && h < 12 -> h += 12
                noon && h < 6 -> h += 12
                night && h in 6..11 -> h += 12
                night && h == 12 -> { h = 0; nextDay = true }
                night && h < 6 -> nextDay = true
            }
            time = LocalTime.of(h, m)
        } else {
            time = when {
                afternoon -> LocalTime.of(16, 0)
                noon -> LocalTime.of(13, 0)
                evening -> LocalTime.of(19, 0)
                night -> LocalTime.of(21, 0)
                dayWord == "היום" -> return Found(null, tidy(rest)) // a day that is already here, no hour
                else -> LocalTime.of(8, 0)
            }
        }

        var result = date.atTime(time)
        if (nextDay) result = result.plusDays(1)
        if (!result.isAfter(now)) {
            // "היום בחמש" said in the afternoon means 17:00; with no day at all, the next such hour.
            if (dayWord == "היום") {
                if (partWord == null && time.hour < 12) result = result.plusHours(12)
                if (!result.isAfter(now)) return Found(null, tidy(rest))
            } else {
                result = result.plusDays(1)
            }
        }
        return Found(iso(result), tidy(rest))
    }

    private fun relative(text: String, now: LocalDateTime): Found? {
        fun found(m: MatchResult, minutes: Int) = Found(iso(now.plusMinutes(minutes.toLong())), tidy(text.removeRange(m.range)))
        halfHour.find(text)?.let { return found(it, 30) }
        quarterHour.find(text)?.let { return found(it, 15) }
        twoHours.find(text)?.let { return found(it, 120 + extra(it.groupValues[1])) }
        oneHour.find(text)?.let { return found(it, 60 + extra(it.groupValues[1])) }
        inMinutes.find(text)?.let { return found(it, value(it.groupValues[1])) }
        inHours.find(text)?.let { return found(it, value(it.groupValues[1]) * 60) }
        return null
    }

    private fun extra(s: String): Int = when (s) { "חצי" -> 30; "רבע" -> 15; else -> 0 }

    private fun iso(t: LocalDateTime) = t.withSecond(0).withNano(0).toString()

    private fun tidy(s: String) = s.replace(Regex("\\s+"), " ").trim(' ', ',', '.')
}
