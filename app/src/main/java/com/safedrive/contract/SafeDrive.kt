package com.safedrive.contract

import android.content.Context
import com.safedrive.mock.MockBrain
import com.safedrive.mock.MockMessageSender
import com.safedrive.mock.MockVoice
import com.safedrive.system.NotificationReplySender

/**
 * המקום היחיד שמחבר בין החלקים.
 * כל עוד חלק אמיתי לא מוכן, משתמשים בדמה שלו. כשהוא מוכן מחליפים כאן שורה אחת.
 */
object SafeDrive {
    var sender: MessageSender = MockMessageSender()
    var brain: Brain = MockBrain { sender }
    var voice: Voice = MockVoice()

    private var initialized = false

    /** Wires the parts that need a Context. Called from MainActivity and the notification listener. */
    @Synchronized
    fun init(context: Context) {
        if (initialized) return
        initialized = true
        sender = NotificationReplySender(context.applicationContext)
    }
}
