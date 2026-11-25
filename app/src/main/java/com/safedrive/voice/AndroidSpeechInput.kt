package com.safedrive.voice

import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import com.safedrive.brain.DialogLog
import com.safedrive.brain.Ears
import com.safedrive.brain.ListenMode
import com.safedrive.brain.SpeechUnavailableException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/**
 * Hebrew STT with Android's built-in SpeechRecognizer (first candidate in the STT comparison;
 * a Whisper implementation of [Ears] comes next). Silence / no-match / timeout → null.
 *
 * Note: many recognizers ignore the silence-length extras and stop after ~1-2 s of pause, which
 * is fine for commands but cuts long dictation short. That is one of the things the Whisper
 * comparison should measure.
 */
class AndroidSpeechInput(
    private val context: Context,
    private val focus: AudioFocusManager,
    private val log: DialogLog,
) : Ears {

    private val main = Handler(Looper.getMainLooper())
    private var recognizer: SpeechRecognizer? = null
    private val tone = ToneGenerator(AudioManager.STREAM_MUSIC, 70)

    override suspend fun listen(mode: ListenMode, timeoutMs: Long): String? = withContext(Dispatchers.Main) {
        if (!SpeechRecognizer.isRecognitionAvailable(context)) {
            log.log("⚠️ אין מנוע זיהוי דיבור במכשיר")
            return@withContext null
        }
        focus.acquire()
        try {
            cue(ListenCue.OPEN) // "recording started" (spec 2.7), plus a short vibration
            delay(300) // let the beep (and any TTS tail) fade before the recognizer opens the mic
            // A blank result inside the start window (recognizer fired on the beep / TTS tail and
            // timed out before the driver began) restarts the recognizer instead of ending the listen.
            val text = listenUntilSpeech(timeoutMs, SystemClock::elapsedRealtime) { remaining -> recognizeOnce(mode, remaining) }
            // Mic closed: heard / nothing. Not on an exception (no reception, barge-in): see ListenCues.
            cue(ListenCues.after(text))
            text
        } finally {
            focus.release()
        }
    }

    /**
     * One recognition. [startTimeoutMs] is only for speech to begin; after onBeginningOfSpeech the
     * recognizer may finish up to [ListenMode.maxMs] (see [awaitSpeech]). Before, a hard 6 s cap
     * cancelled answers that started after ~3 s (issue #14).
     */
    /** SPEC 8 latency: set in onEndOfSpeech, read in onResults (main thread only). */
    private var speechEndedAt: Long? = null

    override var lastRecognitionMs: Long = 0
        private set

    private suspend fun recognizeOnce(mode: ListenMode, startTimeoutMs: Long): String? {
        speechEndedAt = null
        lastRecognitionMs = 0
        val r = recognizer ?: SpeechRecognizer.createSpeechRecognizer(context).also { recognizer = it }
        val speechStarted = CompletableDeferred<Unit>()
        val result = CompletableDeferred<String?>()
        r.setRecognitionListener(object : RecognitionListener {
            override fun onResults(results: Bundle?) {
                lastRecognitionMs = speechEndedAt?.let { SystemClock.elapsedRealtime() - it } ?: 0
                result.complete(results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull())
            }

            override fun onError(error: Int) {
                if (error in NO_NETWORK_ERRORS) {
                    // No reception (Hebrew recognition needs the network): tell the dialog, don't
                    // fake silence and don't keep restarting (issue: offline behaviour).
                    log.log("📵 STT error $error")
                    result.completeExceptionally(SpeechUnavailableException())
                    return
                }
                // ERROR_CLIENT after our own cancel() is expected, not worth a log line.
                val expected = error == SpeechRecognizer.ERROR_NO_MATCH || error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT ||
                    (error == SpeechRecognizer.ERROR_CLIENT && result.isCompleted)
                if (!expected) log.log("⚠️ STT error $error")
                result.complete(null)
            }

            override fun onReadyForSpeech(params: Bundle?) {}
            override fun onBeginningOfSpeech() {
                speechStarted.complete(Unit)
            }
            override fun onRmsChanged(rmsdB: Float) {}
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() {
                speechEndedAt = SystemClock.elapsedRealtime()
            }
            override fun onPartialResults(partialResults: Bundle?) {}
            override fun onEvent(eventType: Int, params: Bundle?) {}
        })

        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "he-IL")
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, mode.endSilenceMs)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, mode.endSilenceMs)
        }
        r.startListening(intent)
        try {
            val text = awaitSpeech(startTimeoutMs, mode.maxMs, speechStarted, result)
            if (text == null && !result.isCompleted) {
                result.complete(null) // mark as ours, so the ERROR_CLIENT that follows is not logged
                r.cancel()
            }
            return text
        } catch (e: kotlinx.coroutines.CancellationException) {
            result.complete(null)
            main.post { r.cancel() } // barge-in / Drive Mode off while listening
            throw e
        }
    }

    private fun cue(c: ListenCue) {
        tone.startTone(c.tone, c.durationMs)
        if (c.vibrateMs > 0) {
            // VIBRATE is an install-time permission; a device without a vibrator just skips it.
            context.getSystemService(Vibrator::class.java)
                ?.takeIf { it.hasVibrator() }
                ?.vibrate(VibrationEffect.createOneShot(c.vibrateMs, VibrationEffect.DEFAULT_AMPLITUDE))
        }
    }

    private companion object {
        /** NETWORK_TIMEOUT, NETWORK, SERVER, SERVER_DISCONNECTED, LANGUAGE_UNAVAILABLE (offline pack missing). */
        val NO_NETWORK_ERRORS = setOf(1, 2, 4, 11, 13)
    }

    fun destroy() {
        recognizer?.destroy()
        recognizer = null
        tone.release()
    }
}
