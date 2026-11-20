package com.safedrive.voice

import kotlinx.coroutines.Deferred
import kotlinx.coroutines.delay
import kotlinx.coroutines.selects.select
import kotlinx.coroutines.withTimeoutOrNull

/** Pause between a blank attempt and the next one, so a recognizer that fails at once can't spin. */
const val RESTART_GAP_MS = 150L

/**
 * Keeps listening until the driver really says something, within [startTimeoutMs] (issue #18).
 *
 * Some recognizers report start-of-speech on the tail of our own TTS or beep, wait out their end
 * silence and return an empty result before the driver has begun (e.g. dictation after
 * "מה לענות?"). A blank result while the start window is still open is therefore not the answer:
 * [attempt] runs again with the time left. Once the window is over, blank means silence (null).
 *
 * [attempt] gets the remaining start time in ms and returns the recognized text or null.
 * [now] is a monotonic clock in ms (virtual time in tests).
 */
suspend fun listenUntilSpeech(
    startTimeoutMs: Long,
    now: () -> Long,
    attempt: suspend (remainingStartMs: Long) -> String?,
): String? {
    val started = now()
    while (true) {
        val remaining = startTimeoutMs - (now() - started)
        if (remaining <= 0) return null
        val text = attempt(remaining)
        if (!text.isNullOrBlank()) return text
        if (now() - started >= startTimeoutMs - RESTART_GAP_MS) return null
        delay(RESTART_GAP_MS)
    }
}

/**
 * The timing rule for one listen, kept free of Android so it can be unit-tested with virtual time:
 *
 * - The driver gets [startTimeoutMs] to START speaking ([speechStarted] = onBeginningOfSpeech).
 * - Once speech has begun, the recognizer may finish ([result] = onResults / onError) until
 *   [maxMs] after the listen started.
 * - A result that arrives before speech is reported (e.g. no-match) is returned right away.
 *
 * Returns null when nobody spoke in time or the cap was hit; the caller then cancels the
 * recognizer. Silence never approves anything (security rule 5).
 */
suspend fun <T : Any> awaitSpeech(
    startTimeoutMs: Long,
    maxMs: Long,
    speechStarted: Deferred<Unit>,
    result: Deferred<T?>,
): T? = withTimeoutOrNull(maxMs) {
    val beganOrDone = withTimeoutOrNull(startTimeoutMs) {
        select {
            speechStarted.onAwait { true }
            result.onAwait { false }
        }
    }
    if (beganOrDone == null) null else result.await()
}
