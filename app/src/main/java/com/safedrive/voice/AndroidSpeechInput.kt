package com.safedrive.voice

import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import com.safedrive.brain.DialogLog
import com.safedrive.brain.Ears
import com.safedrive.brain.ListenMode
import kotlin.coroutines.resume
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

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
            tone.startTone(ToneGenerator.TONE_PROP_BEEP, 120) // "recording started" cue (spec 2.7)
            delay(180) // don't let the recognizer hear its own beep
            withTimeoutOrNull(timeoutMs) { recognizeOnce(mode) }
        } finally {
            focus.release()
        }
    }

    private suspend fun recognizeOnce(mode: ListenMode): String? = suspendCancellableCoroutine { cont ->
        val r = recognizer ?: SpeechRecognizer.createSpeechRecognizer(context).also { recognizer = it }
        r.setRecognitionListener(object : RecognitionListener {
            override fun onResults(results: Bundle?) {
                val text = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
                if (cont.isActive) cont.resume(text)
            }

            override fun onError(error: Int) {
                if (error != SpeechRecognizer.ERROR_NO_MATCH && error != SpeechRecognizer.ERROR_SPEECH_TIMEOUT) {
                    log.log("⚠️ STT error $error")
                }
                if (cont.isActive) cont.resume(null)
            }

            override fun onReadyForSpeech(params: Bundle?) {}
            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(rmsdB: Float) {}
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() {}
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
        cont.invokeOnCancellation { main.post { r.cancel() } }
    }

    fun destroy() {
        recognizer?.destroy()
        recognizer = null
        tone.release()
    }
}
