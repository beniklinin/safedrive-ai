package com.safedrive.voice

import android.content.Context
import android.media.AudioAttributes
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import com.safedrive.brain.DialogLog
import com.safedrive.brain.Speaker
import java.util.Locale
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import kotlin.coroutines.resume
import kotlinx.coroutines.CancellableContinuation
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.suspendCancellableCoroutine

/**
 * Hebrew on-device TTS (spec 6: device TTS for short confirmations; cloud voice comes later).
 * say() suspends until the utterance is done, stopped or failed.
 */
class AndroidTts(
    context: Context,
    private val focus: AudioFocusManager,
    private val log: DialogLog,
    speechRate: Float = 1.0f,
) : Speaker {

    private val ready = CompletableDeferred<Boolean>()
    private val waiting = ConcurrentHashMap<String, CancellableContinuation<Unit>>()
    private lateinit var tts: TextToSpeech

    init {
        tts = TextToSpeech(context.applicationContext) { status ->
            if (status == TextToSpeech.SUCCESS) {
                configure(speechRate)
            } else {
                log.log("⚠️ TTS לא עלה (status=$status)")
                ready.complete(false)
            }
        }
    }

    private fun configure(speechRate: Float) {
        run {
            val lang = tts.setLanguage(Locale.forLanguageTag("he-IL"))
            if (lang < TextToSpeech.LANG_AVAILABLE) {
                log.log("⚠️ אין קול עברי במנוע ההקראה. התקינו Speech Services by Google + עברית.")
            }
            tts.setSpeechRate(speechRate)
            tts.setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ASSISTANT)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build()
            )
            tts.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(utteranceId: String) {}
                override fun onDone(utteranceId: String) = finish(utteranceId)
                override fun onStop(utteranceId: String, interrupted: Boolean) = finish(utteranceId)

                @Deprecated("Deprecated in Java")
                override fun onError(utteranceId: String) = finish(utteranceId)
                override fun onError(utteranceId: String, errorCode: Int) = finish(utteranceId)
            })
            ready.complete(lang >= TextToSpeech.LANG_AVAILABLE)
        }
    }

    private fun finish(id: String) {
        waiting.remove(id)?.let { if (it.isActive) it.resume(Unit) }
    }

    override suspend fun say(text: String) {
        if (!ready.await()) return
        val id = UUID.randomUUID().toString()
        focus.acquire()
        try {
            suspendCancellableCoroutine { cont ->
                waiting[id] = cont
                cont.invokeOnCancellation { tts.stop() }
                if (tts.speak(text, TextToSpeech.QUEUE_FLUSH, Bundle(), id) != TextToSpeech.SUCCESS) finish(id)
            }
        } finally {
            focus.release()
        }
    }

    override fun stop() {
        if (::tts.isInitialized) tts.stop()
        waiting.keys.toList().forEach(::finish)
    }

    fun shutdown() {
        stop()
        tts.shutdown()
    }
}
