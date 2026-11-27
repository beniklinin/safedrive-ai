package com.safedrive.ui

import com.safedrive.contract.DrivePhase
import com.safedrive.contract.VoiceState

/** What the drive screen says for a voice state. SPEC 5: state only, a few words, never message content. */
data class DriveLabels(val orb: String, val hint: String, val big: String)

/** Pure, unit-tested. */
object DriveUi {
    /**
     * With a dialog [phase] (contract, 25.11) the hint and big lines show the phase; the orb word still
     * follows [state]. A phase's hint + big line together stay within 4 words (Beni). No content, ever.
     */
    fun labels(state: VoiceState, phase: DrivePhase): DriveLabels {
        val base = labels(state)
        return when (phase) {
            DrivePhase.NONE -> base
            DrivePhase.CONFIRM_SEND -> base.copy(hint = "כן / לא", big = "לשלוח?") // approval by voice only (rule 5)
            DrivePhase.SENT -> base.copy(hint = "", big = "נשלח ✓")
            DrivePhase.NO_SIGNAL -> base.copy(hint = "", big = "אין קליטה")
        }
    }

    fun labels(state: VoiceState): DriveLabels = when (state) {
        VoiceState.IDLE -> DriveLabels(orb = "ממתין", hint = "אפשר להגיד \"תקריא הודעות\"", big = "לחץ כדי לדבר")
        VoiceState.LISTENING -> DriveLabels(orb = "מקשיב...", hint = "מקשיב לך", big = "דבר עכשיו")
        VoiceState.THINKING -> DriveLabels(orb = "חושב...", hint = "רק רגע", big = "רגע...")
        VoiceState.SPEAKING -> DriveLabels(orb = "מדבר", hint = "מקריא בקול", big = "לעצירה: עצור")
    }

    /** How long "נשלח ✓" / "אין קליטה" stay on screen when the dialog ends right after them. */
    const val PHASE_HOLD_MS = 2_000L

    /** Phases worth a short glance after the dialog moves on. */
    fun holdsOnScreen(phase: DrivePhase): Boolean = phase == DrivePhase.SENT || phase == DrivePhase.NO_SIGNAL

    /**
     * The phase to show now. Only a NONE waits behind a [held] SENT / NO_SIGNAL that arrived less than
     * [PHASE_HOLD_MS] ago; any other phase (e.g. a new "לשלוח?") shows at once.
     */
    fun shownPhase(latest: DrivePhase, held: DrivePhase?, heldAtMs: Long, nowMs: Long): DrivePhase =
        if (latest == DrivePhase.NONE && held != null && holdsOnScreen(held) && nowMs - heldAtMs < PHASE_HOLD_MS) held
        else latest

    /** "עצור" stops whatever is going on; there is nothing to stop while idle. Only this button stops. */
    fun stopEnabled(state: VoiceState): Boolean = state != VoiceState.IDLE

    /**
     * A tap on the talk circle only starts a turn. IDLE comes only when a conversation ends, so while
     * busy a tap does nothing (no startListening, so it can't stop the conversation by mistake, 27.11).
     */
    fun talkEnabled(state: VoiceState): Boolean = state == VoiceState.IDLE
}
