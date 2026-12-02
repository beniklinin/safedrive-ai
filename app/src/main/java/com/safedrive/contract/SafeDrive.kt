package com.safedrive.contract

import android.content.Context
import com.safedrive.mock.MockBrain
import com.safedrive.mock.MockMessageSender
import com.safedrive.mock.MockVoice
import com.safedrive.system.CarStore
import com.safedrive.system.NotificationReplySender
import com.safedrive.voice.VoiceBrainInstaller

/**
 * המקום היחיד שמחבר בין החלקים.
 * כל עוד חלק אמיתי לא מוכן, משתמשים בדמה שלו. כשהוא מוכן מחליפים כאן שורה אחת.
 */
object SafeDrive {
    var sender: MessageSender = MockMessageSender()
    var brain: Brain = MockBrain { sender }
    var voice: Voice = MockVoice()

    private var initialized = false

    /**
     * Wires the parts that need a Context. Called from MainActivity and the notification listener
     * (main thread), whichever starts first.
     */
    @Synchronized
    fun init(context: Context) {
        if (initialized) return
        initialized = true
        val app = context.applicationContext
        sender = NotificationReplySender(app)

        // Real voice + brain (partner). The brain starts "not driving" and is synced from the saved
        // Drive Mode state: DriveModeController may already have restored that state into the
        // previous (mock) brain, e.g. when the car receiver woke the process first. From here on,
        // DriveModeController reports every change to this brain.
        VoiceBrainInstaller.install(app)
        brain.driveMode(CarStore(app).state().on)
    }
}
