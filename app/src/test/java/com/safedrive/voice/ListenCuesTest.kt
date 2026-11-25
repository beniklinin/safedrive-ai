package com.safedrive.voice

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ListenCuesTest {
    @Test fun heardSpeechClosesWithTheHeardCue() = assertEquals(ListenCue.HEARD, ListenCues.after("כן שלח"))

    @Test fun silenceOrBlankClosesWithTheNothingCue() {
        assertEquals(ListenCue.NOTHING, ListenCues.after(null))
        assertEquals(ListenCue.NOTHING, ListenCues.after(""))
        assertEquals(ListenCue.NOTHING, ListenCues.after("   "))
    }

    @Test fun eachCueSoundsDifferent() =
        assertEquals(ListenCue.entries.size, ListenCue.entries.map { it.tone }.toSet().size)

    @Test fun onlyTheOpeningCueVibrates() {
        assertTrue(ListenCue.OPEN.vibrateMs in 1..100) // short: a tap, not a buzz
        assertEquals(0L, ListenCue.HEARD.vibrateMs)
        assertEquals(0L, ListenCue.NOTHING.vibrateMs)
    }

    @Test fun cuesAreShortEnoughNotToCoverSpeech() =
        ListenCue.entries.forEach { assertTrue(it.name, it.durationMs <= 200) }
}
