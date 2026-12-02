package com.safedrive.voice

import android.media.ToneGenerator

/**
 * Eyes-free cues around a listen (SPEC 2.7 "צליל קצר מסמן שההקלטה התחילה"; Beni approved the closing
 * cue and the vibration on 2026-11-24). The driver never has to look to know the mic is open or closed.
 *
 * Pure (no Android calls besides the tone constants), so it is unit-tested.
 */
enum class ListenCue(val tone: Int, val durationMs: Int, val vibrateMs: Long) {
    /** The mic is about to open: one beep and a short vibration. */
    OPEN(ToneGenerator.TONE_PROP_BEEP, 120, 60),

    /** Speech was heard: a rising double beep. */
    HEARD(ToneGenerator.TONE_PROP_ACK, 150, 0),

    /** The listen ended with nothing heard: a low tone. */
    NOTHING(ToneGenerator.TONE_PROP_NACK, 150, 0),
}

object ListenCues {
    /**
     * The closing cue for a finished listen. No cue when the listen throws (no reception: the voice
     * says "אין קליטה" right away; barge-in / Drive Mode off: the driver stopped it).
     */
    fun after(text: String?): ListenCue = if (text.isNullOrBlank()) ListenCue.NOTHING else ListenCue.HEARD
}
