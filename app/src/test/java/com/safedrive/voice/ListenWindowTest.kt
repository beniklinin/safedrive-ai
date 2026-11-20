package com.safedrive.voice

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The listen timing from issue #14 (Beni's e2e test), in virtual time:
 * 6 s to START speaking (command), then up to 15 s for the recognizer to finish.
 */
class ListenWindowTest {

    private val start = 6_000L
    private val max = 15_000L

    /** A fake recognizer: speech begins at [beginAt] ms (null = never), result at [resultAt] ms (null = never). */
    private fun TestScope.recognizer(beginAt: Long?, resultAt: Long?, text: String? = "תקריא הודעות"):
        Pair<CompletableDeferred<Unit>, CompletableDeferred<String?>> {
        val began = CompletableDeferred<Unit>()
        val result = CompletableDeferred<String?>()
        if (beginAt != null) launch { delay(beginAt); began.complete(Unit) }
        if (resultAt != null) launch { delay(resultAt); result.complete(text) }
        return began to result
    }

    @Test fun answerThatStartsLateAndEndsAfterSixSecondsIsKept() = runTest {
        // Beni's log: speech starts ~3 s in, result arrives ~9 s in. The old hard 6 s cap lost it.
        val (began, result) = recognizer(beginAt = 3_000, resultAt = 9_000)
        assertEquals("תקריא הודעות", awaitSpeech(start, max, began, result))
        assertEquals(9_000, currentTime)
    }

    @Test fun nobodySpeaksWithinTheStartWindowIsSilence() = runTest {
        val (began, result) = recognizer(beginAt = null, resultAt = 7_000) // a late result without speech
        assertNull(awaitSpeech(start, max, began, result))
        assertEquals(start, currentTime)
    }

    @Test fun speechThatNeverFinishesStopsAtTheHardCap() = runTest {
        val (began, result) = recognizer(beginAt = 1_000, resultAt = null)
        assertNull(awaitSpeech(start, max, began, result))
        assertEquals(max, currentTime)
    }

    @Test fun anEarlyNoMatchReturnsImmediately() = runTest {
        val (began, result) = recognizer(beginAt = null, resultAt = 800, text = null)
        assertNull(awaitSpeech(start, max, began, result))
        assertEquals(800, currentTime)
    }

    @Test fun aQuickAnswerIsNotDelayed() = runTest {
        val (began, result) = recognizer(beginAt = 400, resultAt = 2_100, text = "כן")
        assertEquals("כן", awaitSpeech(start, max, began, result))
        assertEquals(2_100, currentTime)
    }

    // ---------------------------------------------------------------- issue #18: blank result inside the start window

    /** Runs [listenUntilSpeech] (8 s start window, like dictation) over scripted attempts; returns text and attempt count. */
    private suspend fun TestScope.retrying(vararg attempts: Pair<Long, String?>): Pair<String?, Int> {
        var n = 0
        val text = listenUntilSpeech(8_000, { testScheduler.currentTime }) { _ ->
            val (lastsMs, result) = attempts.getOrElse(n) { 1_000L to null }
            n++
            delay(lastsMs)
            result
        }
        return text to n
    }

    @Test fun blankResultFromTheBeepTailRestartsAndCatchesTheDictation() = runTest {
        // Beni's log 11:30: start-of-speech after 0.5 s, empty result at ~2.7 s, the driver begins after that.
        val (text, attempts) = retrying(2_700L to "", 4_000L to "אני מגיע בעוד רבע שעה")
        assertEquals("אני מגיע בעוד רבע שעה", text)
        assertEquals(2, attempts)
    }

    @Test fun nullFromAnEarlyNoMatchAlsoRestarts() = runTest {
        val (text, attempts) = retrying(300L to null, 300L to null, 2_000L to "כן")
        assertEquals("כן", text)
        assertEquals(3, attempts)
    }

    @Test fun realSilenceStillEndsWhenTheStartWindowIsOver() = runTest {
        val (text, attempts) = retrying(2_500L to "", 2_500L to "", 2_500L to "", 2_500L to "")
        assertNull(text)
        assertTrue("bounded by the 8 s window, got $attempts attempts", attempts <= 4)
        assertTrue("ended at ${currentTime} ms", currentTime <= 8_000 + 2_500)
    }

    @Test fun anAnswerOnTheFirstTryIsNotRetried() = runTest {
        val (text, attempts) = retrying(1_500L to "שלח")
        assertEquals("שלח", text)
        assertEquals(1, attempts)
    }

    @Test fun recognitionUnavailableIsNotRetried() = runTest {
        var attempts = 0
        val thrown = runCatching {
            listenUntilSpeech(8_000, { testScheduler.currentTime }) { _ ->
                attempts++
                throw com.safedrive.brain.SpeechUnavailableException()
            }
        }.exceptionOrNull()
        assertTrue(thrown is com.safedrive.brain.SpeechUnavailableException)
        assertEquals(1, attempts) // no restart loop against a dead network
    }

    @Test fun aLongBlankAttemptThatOutlivesTheWindowIsNotRetried() = runTest {
        val (text, attempts) = retrying(9_000L to "")
        assertNull(text)
        assertEquals(1, attempts)
    }
}
