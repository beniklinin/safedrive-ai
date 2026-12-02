package com.safedrive.brain

import com.safedrive.contract.Brain
import com.safedrive.contract.DrivePhase
import com.safedrive.contract.IncomingMessage
import com.safedrive.contract.StateListener
import com.safedrive.contract.Voice
import com.safedrive.contract.VoiceState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** Forwards voice states to whichever listener the drive screen registered (may change or be null). */
class StateRelay : StateListener {
    @Volatile var target: StateListener? = null

    override fun onStateChange(state: VoiceState) {
        target?.onStateChange(state)
    }

    override fun onPhase(phase: DrivePhase) {
        target?.onPhase(phase)
    }
}

/**
 * The partner's side of the shared contract: implements both [Brain] and [Voice].
 * The system calls onMessage / driveMode; the screen or wheel button calls startListening.
 * Runs one dialog at a time on [scope] (main thread). Messages arriving mid-dialog are queued
 * and read later on "תקרא לי הודעות".
 */
class VoiceController(
    private val engine: DialogEngine,
    private val speaker: Speaker,
    private val scope: CoroutineScope,
    private val log: DialogLog,
    private val relay: StateRelay,
) : Brain, Voice {

    // Not driving until Drive Mode says so: SafeDrive.init syncs this from the saved Drive Mode state
    // right after install, and DriveModeController calls driveMode() on every change. Starting at
    // true would read messages aloud in a parked car if the sync were ever missed.
    private var driving = false
    private var job: Job? = null

    override fun setStateListener(listener: StateListener?) {
        relay.target = listener
    }

    override fun driveMode(on: Boolean) {
        scope.launch {
            driving = on
            log.log(if (on) "🚗 מצב נהיגה פעיל" else "🅿️ מצב נהיגה כבוי")
            if (!on) stopCurrent()
        }
    }

    /** May be called from the notification listener thread; hops to [scope]. */
    override fun onMessage(msg: IncomingMessage) {
        scope.launch {
            if (!driving) return@launch
            if (job?.isActive == true) {
                engine.enqueue(msg)
                log.log("📥 queued ${msg.id}")
            } else {
                job = scope.launch { engine.handleIncoming(msg) }
            }
        }
    }

    /**
     * #54: a reminder rang. While driving it is read aloud; a running dialog is never interrupted:
     * the reminder waits until it ends. Parked: nothing is said (the notification is enough).
     */
    fun remind(text: String) {
        scope.launch {
            if (!driving) return@launch
            // One thread (Main): after join, nothing can slip in before the check below runs again.
            while (job?.isActive == true) job?.join()
            if (!driving) return@launch
            job = scope.launch { engine.handleReminder(text) }
        }
    }

    /** A tap while something is happening = stop (spec 2.5 barge-in, button version). */
    override fun startListening() {
        scope.launch {
            if (job?.isActive == true) {
                stopCurrent()
                log.log("⏹ עצרתי")
            } else {
                job = scope.launch { engine.handleUserTurn() }
            }
        }
    }

    private fun stopCurrent() {
        speaker.stop()
        job?.cancel() // cancelling can never send: sendReply only runs after an explicit "שלח"
    }
}
