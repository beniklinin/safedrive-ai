package com.safedrive.mock

import android.os.Handler
import android.os.Looper
import android.util.Log
import com.safedrive.contract.Brain
import com.safedrive.contract.IncomingMessage
import com.safedrive.contract.MessageSender
import com.safedrive.contract.StateListener
import com.safedrive.contract.Voice
import com.safedrive.contract.VoiceState

private const val TAG = "SafeDriveMock"

/** דמה של המוח: רושם ללוג ועונה ״קיבלתי״ על כל הודעה שאינה מקבוצה. */
class MockBrain(private val sender: () -> MessageSender) : Brain {
    override fun onMessage(msg: IncomingMessage) {
        Log.d(TAG, "onMessage: $msg")
        if (!msg.isGroup) sender().sendReply(msg.id, "קיבלתי (תשובת דמה)")
    }

    override fun driveMode(on: Boolean) {
        Log.d(TAG, "driveMode: $on")
    }
}

/** דמה של הקול: עובר בין המצבים כל שנייה, כדי שאפשר לבנות את מסך הנהיגה. */
class MockVoice : Voice {
    private val handler = Handler(Looper.getMainLooper())
    private var listener: StateListener? = null

    override fun setStateListener(listener: StateListener?) {
        this.listener = listener
    }

    override fun startListening() {
        val steps = listOf(VoiceState.LISTENING, VoiceState.THINKING, VoiceState.SPEAKING, VoiceState.IDLE)
        steps.forEachIndexed { i, state ->
            handler.postDelayed({ listener?.onStateChange(state) }, i * 1000L)
        }
    }
}

/** דמה של המערכת, בשביל השותף: רושם ללוג במקום לשלוח. */
class MockMessageSender : MessageSender {
    override fun sendReply(id: String, text: String): Boolean {
        Log.d(TAG, "sendReply($id): $text")
        return true
    }
}
