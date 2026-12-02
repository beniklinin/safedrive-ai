package com.safedrive.ui

import com.safedrive.contract.VoiceState
import com.safedrive.contract.VoiceState.IDLE
import com.safedrive.contract.VoiceState.LISTENING
import com.safedrive.contract.VoiceState.SPEAKING
import com.safedrive.contract.VoiceState.THINKING
import org.junit.Assert.assertEquals
import org.junit.Test

class VoiceTrialTest {
    private fun run(vararg states: VoiceState) =
        states.fold(TrialResult.WAITING) { r, s -> VoiceTrial.next(r, s) }

    @Test fun listenThenSpeakIsSuccess() = assertEquals(TrialResult.SUCCESS, run(LISTENING, THINKING, SPEAKING))

    @Test fun successStaysAfterIdle() = assertEquals(TrialResult.SUCCESS, run(LISTENING, SPEAKING, IDLE))

    @Test fun listenThenIdleIsNotHeard() = assertEquals(TrialResult.NOT_HEARD, run(LISTENING, IDLE))

    @Test fun retryAfterNotHeardCanSucceed() =
        assertEquals(TrialResult.SUCCESS, run(LISTENING, IDLE, LISTENING, SPEAKING))

    @Test fun speakingWithoutListeningIsNotSuccess() = assertEquals(TrialResult.WAITING, run(SPEAKING, IDLE))
}
