package com.safedrive.contract

/*
 * הממשק המשותף בין החלקים (סעיף 9 באפיון).
 * אלה נקודות החיבור היחידות בין המערכת (בני) לקול וה-AI (השותף).
 * לא משנים את הקובץ הזה בלי הסכמה של שניכם.
 */

/** הודעה נכנסת, כפי שהמערכת קוראת אותה מההתראה. */
data class IncomingMessage(
    val id: String,
    val sender: String,
    val text: String,
    val app: SourceApp,
    val isGroup: Boolean,
    val timestamp: Long = System.currentTimeMillis(),
)

enum class SourceApp { WHATSAPP, SMS, TELEGRAM }

/** מצב הקול, שמסך הנהיגה מציג כצבע העיגול. */
enum class VoiceState {
    IDLE,       // ממתין – אפור
    LISTENING,  // מקשיב – כחול
    THINKING,   // חושב – סגול
    SPEAKING,   // מדבר – ירוק
}

/** המוח (השותף). המערכת של בני קוראת לו. */
interface Brain {
    fun onMessage(msg: IncomingMessage)
    fun driveMode(on: Boolean)
}

/** הקול (השותף). כפתור המסך או ההגה (בני) קורא לו. */
interface Voice {
    fun startListening()
    fun setStateListener(listener: StateListener?)
}

/** מסך הנהיגה (בני). הקול מדווח לו על שינוי מצב. */
fun interface StateListener {
    fun onStateChange(state: VoiceState)
}

/** המערכת (בני). המוח קורא לה רק אחרי ״שלח״ מפורש של הנהג. */
fun interface MessageSender {
    /** @return true אם התשובה נשלחה */
    fun sendReply(id: String, text: String): Boolean
}
