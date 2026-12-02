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

/**
 * מה מסך הנהיגה מציג מעבר לעיגול (אפיון 5: מצב בלבד, אף פעם לא תוכן). הוסכם עם בני, 25.11.
 * NONE: רק העיגול. CONFIRM_SEND: נשאלה "לשלוח?" (האישור קולי בלבד, כלל 5).
 * SENT: ‏sendReply החזיר true. NO_SIGNAL: אין קליטה או אין חיבור לשרת.
 * בסוף כל שיחה חוזרים ל-NONE. המסך יכול להשאיר "נשלח ✓" / "אין קליטה" עוד כ-2 שנ'.
 */
enum class DrivePhase { NONE, CONFIRM_SEND, SENT, NO_SIGNAL }

/** המוח (השותף). המערכת של בני קוראת לו. */
interface Brain {
    fun onMessage(msg: IncomingMessage)
    fun driveMode(on: Boolean)
}

/**
 * הקול (השותף). כפתור המסך או ההגה (בני) קורא לו.
 * startListening(): כשאין שיחה פעילה, מתחיל תור הקשבה. כשיש שיחה פעילה, עוצר אותה (ולעולם לא שולח).
 * מסך הנהיגה קורא לה באמצע שיחה רק מכפתור "עצור". נגיעה בעיגול באמצע שיחה לא קוראת לה (27.11).
 */
interface Voice {
    fun startListening()
    fun setStateListener(listener: StateListener?)
}

/** מסך הנהיגה (בני). הקול מדווח לו על שינוי מצב. */
fun interface StateListener {
    fun onStateChange(state: VoiceState)

    /** אופציונלי: שלב השיחה. ברירת המחדל מתעלמת, כך שמסך שלא מציג אותו ממשיך להתקמפל. */
    fun onPhase(phase: DrivePhase) {}
}

/** המערכת (בני). המוח קורא לה רק אחרי ״שלח״ מפורש של הנהג. */
fun interface MessageSender {
    /**
     * @return true אם התשובה נשלחה. false = לא נשלחה, כי ההתראה המקורית או כפתור התשובה שלה כבר לא
     * קיימים (נפתחה, נמחקה או הוחלפה). המוח שומר טיוטה ולא מדווח SENT.
     */
    fun sendReply(id: String, text: String): Boolean
}
