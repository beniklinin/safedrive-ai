package com.safedrive.brain

import com.safedrive.contract.IncomingMessage
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Drive Mode gating: the brain only talks while Drive Mode says the driver is driving. */
class VoiceControllerTest {

    private class CountingSpeaker : Speaker {
        val said = mutableListOf<String>()
        override suspend fun say(text: String) { said += text }
        override fun stop() {}
    }

    private class SilentEars : Ears {
        override suspend fun listen(mode: ListenMode, timeoutMs: Long): String? = null
    }

    private class NoAi : AiClient {
        override suspend fun intent(utterance: String, dictation: Boolean) = IntentResult(Intents.UNKNOWN)
        override suspend fun draftReply(msg: IncomingMessage, instruction: String) = ""
        override suspend fun summarize(msg: IncomingMessage) = ""
    }

    private fun TestScope.controller(speaker: CountingSpeaker): VoiceController {
        val relay = StateRelay()
        val engine = DialogEngine(speaker, SilentEars(), NoAi(), { TestSender() }, InMemoryStores(), InMemoryStores(), relay)
        return VoiceController(engine, speaker, this, DialogLog { }, relay)
    }

    @Test fun startsNotDrivingSoAMessageBeforeTheSyncIsNotReadAloud() = runTest {
        val speaker = CountingSpeaker()
        val c = controller(speaker)
        c.onMessage(message())
        advanceUntilIdle()
        assertTrue("parked car must stay quiet: ${speaker.said}", speaker.said.isEmpty())
    }

    @Test fun afterDriveModeOnMessagesAreOffered() = runTest {
        val speaker = CountingSpeaker()
        val c = controller(speaker)
        c.driveMode(true)
        c.onMessage(message())
        advanceUntilIdle()
        assertTrue(speaker.said.isNotEmpty())
    }

    @Test fun driveModeOffSilencesAgain() = runTest {
        val speaker = CountingSpeaker()
        val c = controller(speaker)
        c.driveMode(true)
        c.driveMode(false)
        c.onMessage(message())
        advanceUntilIdle()
        assertEquals(emptyList<String>(), speaker.said)
    }
}
