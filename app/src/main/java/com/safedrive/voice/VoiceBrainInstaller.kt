package com.safedrive.voice

import android.content.Context
import android.util.Log
import com.safedrive.BuildConfig
import com.safedrive.brain.DialogEngine
import com.safedrive.brain.DialogLog
import com.safedrive.brain.InMemoryStores
import com.safedrive.brain.ProxyAiClient
import com.safedrive.brain.StateRelay
import com.safedrive.brain.Transcript
import com.safedrive.brain.VoiceController
import com.safedrive.contract.SafeDrive
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

/**
 * Swaps the partner's mocks in [SafeDrive] for the real voice + brain.
 *
 * The real parts need a Context (speech recognizer, TTS), so this can't be a plain field
 * initializer in SafeDrive.kt. Call once, e.g. in MainActivity.onCreate():
 *
 *     VoiceBrainInstaller.install(this)
 *
 * Until someone calls it, SafeDrive keeps MockBrain / MockVoice. The brain always sends through
 * the current SafeDrive.sender, so swapping the system's sender later needs no change here.
 * Needs the RECORD_AUDIO runtime permission (granted in onboarding); without it listening = silence.
 */
object VoiceBrainInstaller {
    private const val TAG = "SafeDriveVoice"
    private var installed: VoiceController? = null

    @Synchronized
    fun install(
        context: Context,
        log: DialogLog = DialogLog { Log.d(TAG, it) },
        transcript: Transcript = Transcript { }, // production: not kept anywhere
    ): VoiceController {
        installed?.let { return it }

        val app = context.applicationContext
        val focus = AudioFocusManager(app)
        val tts = AndroidTts(app, focus, log)
        val ears = AndroidSpeechInput(app, focus, log)
        val ai = ProxyAiClient(BuildConfig.PROXY_URL, BuildConfig.PROXY_SECRET)
        val stores = InMemoryStores()
        val relay = StateRelay()
        val engine = DialogEngine(tts, ears, ai, { SafeDrive.sender }, stores, stores, relay, log, transcript = transcript)
        // App-lifetime scope: the voice assistant lives as long as the process.
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
        val controller = VoiceController(engine, tts, scope, log, relay)

        if (BuildConfig.PROXY_URL.isBlank()) log.log("⚠️ safedrive.proxyUrl missing in local.properties: AI runs offline")

        SafeDrive.brain = controller
        SafeDrive.voice = controller
        installed = controller
        return controller
    }
}
