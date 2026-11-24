package com.safedrive.ui

import com.safedrive.contract.VoiceState

/** What the drive screen says for a voice state. SPEC 5: state only, a few words, never message content. */
data class DriveLabels(val orb: String, val hint: String, val big: String)

/** Pure, unit-tested. */
object DriveUi {
    fun labels(state: VoiceState): DriveLabels = when (state) {
        VoiceState.IDLE -> DriveLabels(orb = "ממתין", hint = "אפשר להגיד \"תקריא הודעות\"", big = "לחץ כדי לדבר")
        VoiceState.LISTENING -> DriveLabels(orb = "מקשיב...", hint = "מקשיב לך", big = "דבר עכשיו")
        VoiceState.THINKING -> DriveLabels(orb = "חושב...", hint = "רק רגע", big = "רגע...")
        VoiceState.SPEAKING -> DriveLabels(orb = "מדבר", hint = "מקריא בקול", big = "לחץ כדי לעצור")
    }

    /** "עצור" stops whatever is going on (a tap while busy = stop); there is nothing to stop while idle. */
    fun stopEnabled(state: VoiceState): Boolean = state != VoiceState.IDLE
}
