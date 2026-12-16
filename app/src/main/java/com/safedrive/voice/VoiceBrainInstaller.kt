package com.safedrive.voice

import android.content.Context
import android.util.Log
import com.safedrive.BuildConfig
import com.safedrive.brain.AiClient
import com.safedrive.brain.DialogEngine
import com.safedrive.brain.DialogLog
import com.safedrive.brain.InMemoryStores
import com.safedrive.brain.ProxyAiClient
import com.safedrive.brain.StateRelay
import com.safedrive.brain.Transcript
import com.safedrive.brain.records.Records
import com.safedrive.voice.reminders.ReminderScheduler
import com.safedrive.brain.VoiceController
import com.safedrive.contract.MessageSender
import com.safedrive.contract.SafeDrive
import com.safedrive.mock.MockAiClient
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel

/** A wired voice + brain. [close] releases the recognizer, TTS, audio focus and coroutines. */
class VoiceBrain internal constructor(
    val controller: VoiceController,
    private val onClose: () -> Unit,
) : AutoCloseable {
    override fun close() = onClose()
}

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

    /** App-wide wiring: the real voice + brain become SafeDrive.voice / SafeDrive.brain. */
    @Synchronized
    fun install(
        context: Context,
        log: DialogLog = DialogLog { Log.d(TAG, it) },
        transcript: Transcript = Transcript { }, // production: not kept anywhere
    ): VoiceController {
        installed?.let { return it }
        // App lifetime: never closed.
        val controller = build(context, { SafeDrive.sender }, log, transcript).controller
        SafeDrive.brain = controller
        SafeDrive.voice = controller
        // #54: a reminder that rings while driving is read aloud (no contract change: both sides are ours).
        com.safedrive.voice.reminders.ReminderScheduler.voice = controller::remind
        ReminderScheduler.start(context) // dictated reminders ring at their time (#28)
        installed = controller
        return controller
    }

    /**
     * A private voice + brain that touches no global state (SafeDrive is left as is).
     * For test benches such as the debug screen; the caller must [VoiceBrain.close] it.
     */
    fun build(
        context: Context,
        sender: () -> MessageSender,
        log: DialogLog,
        transcript: Transcript = Transcript { },
    ): VoiceBrain {
        val app = context.applicationContext
        val focus = AudioFocusManager(app)
        val tts = AndroidTts(app, focus, log)
        val ears = AndroidSpeechInput(app, focus, log)
        val ai: AiClient =
            if (BuildConfig.MOCK_AI) MockAiClient() // demo mode: no server
            else ProxyAiClient(BuildConfig.PROXY_URL, BuildConfig.PROXY_SECRET)
        val drafts = InMemoryStores() // reply drafts: memory only (rule 1)
        val records = Records.repository(app.filesDir) // the driver's dictated records: kept on the phone (SPEC 2.7)
        val relay = StateRelay()
        val engine = DialogEngine(
            tts, ears, ai, sender, drafts, records, relay, log,
            transcript = transcript, latency = com.safedrive.brain.metrics.LatencyStats.app,
        )
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
        val controller = VoiceController(engine, tts, scope, log, relay)

        if (BuildConfig.MOCK_AI) log.log("demo mode: AI simulated on the phone, no server")
        else if (BuildConfig.PROXY_URL.isBlank()) log.log("⚠️ safedrive.proxyUrl missing in local.properties: AI runs offline")

        return VoiceBrain(controller) {
            controller.setStateListener(null)
            scope.cancel()
            tts.shutdown()
            ears.destroy()
            focus.release()
        }
    }
}
