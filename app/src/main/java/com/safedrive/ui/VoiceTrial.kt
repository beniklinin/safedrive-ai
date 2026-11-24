package com.safedrive.ui

import com.safedrive.contract.VoiceState

/** The short voice trial at the end of the wizard. */
enum class TrialResult { WAITING, LISTENING, SUCCESS, NOT_HEARD }

/**
 * Pure: follows the voice states after a tap on the circle. Listening and then speaking means the
 * microphone, speech recognition and the spoken answer all work. Listening and then back to idle
 * without speaking means nothing was heard. Only states are watched, never what was said.
 */
object VoiceTrial {
    fun next(result: TrialResult, state: VoiceState): TrialResult = when {
        result == TrialResult.SUCCESS -> result
        state == VoiceState.LISTENING -> TrialResult.LISTENING
        state == VoiceState.SPEAKING && result == TrialResult.LISTENING -> TrialResult.SUCCESS
        state == VoiceState.IDLE && result == TrialResult.LISTENING -> TrialResult.NOT_HEARD
        else -> result
    }
}
