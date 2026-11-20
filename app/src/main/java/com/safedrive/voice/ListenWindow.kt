package com.safedrive.voice

import kotlinx.coroutines.Deferred
import kotlinx.coroutines.selects.select
import kotlinx.coroutines.withTimeoutOrNull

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
