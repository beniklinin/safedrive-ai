package com.safedrive.contract

import com.safedrive.mock.MockBrain
import com.safedrive.mock.MockMessageSender
import com.safedrive.mock.MockVoice

/**
 * המקום היחיד שמחבר בין החלקים.
 * כל עוד חלק אמיתי לא מוכן, משתמשים בדמה שלו. כשהוא מוכן מחליפים כאן שורה אחת.
 */
object SafeDrive {
    var sender: MessageSender = MockMessageSender()
    var brain: Brain = MockBrain { sender }
    var voice: Voice = MockVoice()
}
