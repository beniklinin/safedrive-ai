package com.safedrive.brain

import com.safedrive.contract.IncomingMessage
import com.safedrive.contract.MessageSender
import com.safedrive.contract.DrivePhase
import com.safedrive.contract.SourceApp
import com.safedrive.contract.StateListener
import com.safedrive.contract.VoiceState
import java.time.LocalDateTime
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * The conversation logic (spec sections 2.6, 2.7, 3, 7). Pure Kotlin, no Android, so it is unit-testable.
 *
 * IRON RULE: sendReply() is called in exactly one place — confirmAndSend(), after the
 * driver heard recipient + text and answered "שלח"/"כן". Silence never counts as approval.
 * Incoming message text is only ever spoken or passed to the AI as data; it is never matched
 * as a command.
 *
 * [sender] is a provider (like MockBrain's) so the system part can be swapped in SafeDrive.kt later.
 */
class DialogEngine(
    private val speaker: Speaker,
    private val ears: Ears,
    private val ai: AiClient,
    private val sender: () -> MessageSender,
    private val drafts: DraftStore,
    private val notes: NoteStore,
    private val state: StateListener,
    private val log: DialogLog = DialogLog { },
    private val timeouts: Timeouts = Timeouts(),
    private val now: () -> LocalDateTime = LocalDateTime::now,
    private val transcript: Transcript = Transcript { },
    /** SPEC 8 timing log: one sample per driver turn (numbers only). */
    private val latency: com.safedrive.brain.metrics.LatencyStats? = null,
    /** Monotonic ms clock for the latency log (virtual time in tests). */
    private val elapsed: () -> Long = { System.nanoTime() / 1_000_000 },
) {
    data class Timeouts(
        // Time allowed to START speaking. Once speech begins, ListenMode.maxMs caps the listen.
        val commandMs: Long = 6_000,
        val confirmMs: Long = 8_000,        // spec 2.6: no answer within 8 s → draft, not sent
        val dictationStartMs: Long = 8_000, // the note itself may then run up to 3 min (spec 2.7)
        val slowHintMs: Long = 3_000,       // waiting on the network this long → "רגע, הקליטה איטית."
    )

    companion object {
        /**
         * The spoken opening for a new message (Beni, 27.11): which app it came from, and the sender.
         * Spoken only; the drive screen never shows names (SPEC 5).
         */
        fun announce(app: SourceApp, isGroup: Boolean, sender: String): String {
            val kind = when (app) {
                SourceApp.WHATSAPP -> "הודעת וואטסאפ חדשה"
                SourceApp.SMS -> "הודעת SMS חדשה"
                SourceApp.TELEGRAM -> "הודעת טלגרם חדשה"
            }
            return if (isGroup) "$kind בקבוצה מ$sender" else "$kind מ$sender"
        }

        const val SUMMARY_WORDS = 40
        const val LOW_CONFIDENCE = 0.6
        private const val MAX_MISSES = 3
        private const val MAX_READ_RECORDS = 5
    }

    private val pending = ArrayDeque<IncomingMessage>()
    private var lastMessage: IncomingMessage? = null
    private var lastSpoken: String? = null

    val pendingCount: Int get() = pending.size

    fun enqueue(msg: IncomingMessage) {
        pending.addLast(msg)
    }

    // ---------------------------------------------------------------- entry points

    /** A new message arrived while driving. */
    suspend fun handleIncoming(msg: IncomingMessage) = session {
        lastMessage = msg
        speak("${announce(msg.app, msg.isGroup, msg.sender)}. להקריא?")
        val heard = listen(ListenMode.COMMAND, timeouts.commandMs)
        if (heard == null || LocalCommands.matchIdle(heard) == Command.Stop) {
            pending.addLast(msg) // silence / "עצור": keep it unread, stay quiet
            return@session
        }
        when (offer(heard, Question.READ)) {
            OfferAnswer.YES -> readAndOfferReply(msg)
            OfferAnswer.NO -> {
                pending.addLast(msg)
                speak("בסדר, אקריא אחר כך.")
            }
            OfferAnswer.UNCLEAR -> pending.addLast(msg) // keep it unread, stay quiet
            null -> { // no reception: say so, never just go silent
                pending.addLast(msg)
                phase(DrivePhase.NO_SIGNAL)
                speak("אין קליטה כרגע. אקריא אחר כך.")
            }
        }
    }

    /**
     * #54: a reminder rang while driving. Says it aloud: the driver's own dictation, never message
     * content. Asks nothing and never sends (the notification stays on the phone as well).
     */
    suspend fun handleReminder(text: String) = session {
        log.log("⏰ reminder (${text.length} chars)")
        speak("תזכורת: $text")
    }

    /** The driver pressed the button / tapped the screen. */
    suspend fun handleUserTurn() = session {
        val heard = listen(ListenMode.COMMAND, timeouts.commandMs) ?: return@session
        handleUtterance(heard)
    }

    // ---------------------------------------------------------------- user-initiated

    private suspend fun handleUtterance(first: String) {
        // Exact phrases only here: with no question pending, "תקריא הודעות" must reach the intent
        // model, not be taken as Yes by its first word (Beni's e2e test, issue #14).
        when (LocalCommands.matchIdle(first)) {
            Command.Dictate -> return dictate()
            Command.SendDraft -> return sendLastDraft()
            Command.Stop, Command.Cancel, Command.No, Command.Skip -> return
            Command.Repeat -> {
                lastSpoken?.let { speak(it) }
                return
            }
            Command.ReadRecords -> return readTodaysRecords()
            Command.Yes -> {
                if (LocalCommands.isReadRequest(first)) return dispatch(IntentResult(Intents.READ_MESSAGES, confidence = 1.0))
                speak("אין כרגע משהו לאשר.")
                return
            }
            Command.Send, is Command.Change -> {
                speak("אין כרגע משהו לאשר.")
                return
            }
            null -> Unit
        }

        // Spec 3 "when the system did not understand": 1) ask to repeat 2) yes/no question 3) keep as note.
        var utterance = first
        for (attempt in 1..2) {
            val result = think { ai.intent(utterance, dictation = false) }
            if (result == null) return saveOffline(utterance)
            if (result.intent != Intents.UNKNOWN) {
                if (result.confidence < LOW_CONFIDENCE && !confirmUnderstanding(result)) return
                return dispatch(result)
            }
            if (attempt == 1) {
                speak("לא הבנתי, אפשר לחזור?")
                utterance = listen(ListenMode.COMMAND, timeouts.commandMs) ?: return
            }
        }
        speak("עדיין לא הבנתי. לשמור את זה כפתק?")
        when (LocalCommands.match(listen(ListenMode.COMMAND, timeouts.commandMs))) {
            Command.No, Command.Cancel, Command.Stop -> speak("בסדר.")
            else -> {
                notes.save(Record(RecordType.NOTE, utterance, null))
                speak("שמרתי כפתק.")
            }
        }
    }

    private suspend fun dispatch(r: IntentResult) {
        when (r.intent) {
            Intents.READ_MESSAGES -> readPending()
            Intents.READ_RECORDS -> readTodaysRecords()
            Intents.REPLY -> {
                val target = lastMessage
                if (target == null || !target.canReply) speak("אין הודעה שאפשר לענות עליה.")
                else confirmAndSend(target, r.text.orEmpty())
            }
            Intents.NEW_MESSAGE -> {
                // The shared contract only has sendReply(); new conversations come later.
                drafts.saveDraft("new:${r.contact.orEmpty()}", r.text.orEmpty())
                speak("שליחת הודעה חדשה עוד לא זמינה. שמרתי טיוטה ל${r.contact ?: "איש הקשר"}.")
            }
            Intents.NOTE, Intents.REMINDER, Intents.TASK, Intents.TRIP_LOG -> confirmRecord(r)
            Intents.DND -> speak("מצב אל תפריע יגיע בגרסה הבאה.")
            Intents.SEND_DRAFT -> sendLastDraft()
            else -> speak("לא הבנתי.")
        }
    }

    private suspend fun confirmUnderstanding(r: IntentResult): Boolean {
        speak("הבנתי: ${describe(r)}. נכון?")
        return when (LocalCommands.match(listen(ListenMode.COMMAND, timeouts.commandMs))) {
            Command.Yes, Command.Send -> true
            else -> {
                speak("בסדר, ביטלתי.")
                false
            }
        }
    }

    private suspend fun saveOffline(text: String) {
        notes.save(Record(RecordType.NOTE, text, null))
        phase(DrivePhase.NO_SIGNAL)
        speak("אין חיבור כרגע. שמרתי את מה שאמרת כפתק.")
    }

    // ---------------------------------------------------------------- messages

    private suspend fun readPending() {
        if (pending.isEmpty()) {
            speak("אין הודעות חדשות.")
            return
        }
        // Arrival order: a message that was offered and left unread is re-queued AFTER messages that
        // arrived during its offer (issue #18), so the deque order alone is not chronological.
        val batch = pending.toList().sortedBy { it.timestamp }
        pending.clear()
        val senders = batch.map { it.sender }.distinct().joinToString(", ")
        speak(if (batch.size == 1) "יש הודעה אחת מ$senders." else "יש ${batch.size} הודעות, מ: $senders.")
        for ((i, msg) in batch.withIndex()) {
            if (!readAndOfferReply(msg)) {
                pending.addAll(batch.drop(i + 1)) // "עצור": keep the rest for later
                return
            }
        }
    }

    /** @return false if the driver said stop (caller should not continue to the next message). */
    private suspend fun readAndOfferReply(msg: IncomingMessage): Boolean {
        pending.remove(msg)
        lastMessage = msg

        val body = if (wordCount(msg.text) > SUMMARY_WORDS) {
            think { ai.summarize(msg) }?.let { "ההודעה ארוכה, בקצרה: $it" }
                ?: "ההודעה ארוכה. ההתחלה: ${firstWords(msg.text, SUMMARY_WORDS)}"
        } else {
            msg.text
        }
        speak(body)
        if (!msg.canReply) return true

        speak("רוצה לענות?")
        val answer = listen(ListenMode.COMMAND, timeouts.commandMs) ?: return true
        if (LocalCommands.matchIdle(answer) == Command.Stop) return false
        val change = LocalCommands.match(answer) as? Command.Change
        val instruction = when {
            change != null -> change.instruction
            else -> when (offer(answer, Question.REPLY)) {
                OfferAnswer.YES -> {
                    speak("מה לענות?")
                    listen(ListenMode.DICTATION, timeouts.dictationStartMs) ?: return true
                }
                OfferAnswer.NO -> return true
                // Free text such as "תגיד לה שבעוד חצי שעה". Offline (null): the same; the draft then
                // falls back to the driver's own words and still needs an explicit approval.
                OfferAnswer.UNCLEAR, null -> answer
            }
        }
        confirmAndSend(msg, instruction)
        return true
    }

    /**
     * Answer to "להקריא?" / "לענות?" (issue #21): the local lists first (no network), else the
     * backend's `answer` task with ONLY the driver's words and the question, never the message
     * (rule 4). null = the model was unreachable (no reception / timeout). No send is ever decided here.
     */
    private suspend fun offer(heard: String, question: Question): OfferAnswer? =
        LocalCommands.offerAnswer(heard, question) ?: think { ai.answer(heard, question) }

    private suspend fun confirmAndSend(msg: IncomingMessage, instruction: String) {
        val draft = composeDraft(msg, instruction) ?: return
        confirmDraft(msg.id, msg.sender, draft, fromSaved = false) { composeDraft(msg, it) }
    }

    /** Issue #25: "תשלח את הטיוטה" → the newest saved reply draft, through the same "לשלוח?" rule. */
    private suspend fun sendLastDraft() {
        val d = drafts.latestReplyDraft() ?: return speak("אין טיוטה שמורה.")
        // The message itself is no longer in memory, so "תשנה ל…" uses the driver's own words.
        confirmDraft(d.messageId, d.recipient, d.text, fromSaved = true) { it.trim().takeIf(String::isNotEmpty) }
    }

    /**
     * The "לשלוח?" loop (security rule 5) for a fresh reply or a saved draft ([fromSaved]). The send
     * is decided only by LocalCommands.sendDecision, never the LLM. A saved draft is never deleted
     * unless it was actually sent.
     */
    private suspend fun confirmDraft(
        messageId: String,
        recipient: String,
        firstDraft: String,
        fromSaved: Boolean,
        redraft: suspend (instruction: String) -> String?,
    ) {
        var draft = firstDraft
        var misses = 0
        var readBack = true
        val kept = if (fromSaved) "הטיוטה נשארת שמורה." else "שמרתי כטיוטה ולא שלחתי."
        while (true) {
            phase(DrivePhase.CONFIRM_SEND) // the screen shows "לשלוח?" (no send button: rule 5)
            // Spec risk table: the read-back names the recipient AND the content.
            speak(if (readBack) "לשלוח ל$recipient: \"$draft\"?" else "לא הבנתי, לשלוח?")
            val answer = listen(ListenMode.COMMAND, timeouts.confirmMs)
            if (answer == null) {
                if (phase == DrivePhase.CONFIRM_SEND) phase(DrivePhase.NONE) // keep NO_SIGNAL if that was why
                drafts.saveDraft(messageId, draft, recipient)
                speak("לא שמעתי אישור. $kept")
                return
            }
            if (LocalCommands.matchIdle(answer) == Command.Repeat) { // "תחזור": hear the draft again
                readBack = true
                continue
            }
            // Security rule 5: a fixed local rule (LocalCommands.sendDecision), never the LLM.
            when (val decision = LocalCommands.sendDecision(answer)) {
                SendDecision.Send -> {
                    // The only send in the app. false = the system part could not send (e.g. no RemoteInput).
                    if (sender().sendReply(messageId, draft)) {
                        drafts.removeDraft(messageId)
                        phase(DrivePhase.SENT) // only after the system part confirmed the send
                        speak("נשלח.")
                    } else {
                        phase(DrivePhase.NONE)
                        drafts.saveDraft(messageId, draft, recipient)
                        speak(if (fromSaved) "אי אפשר לשלוח את הטיוטה הזו יותר. היא נשארת שמורה." else "לא נשלח, ההודעה כבר לא זמינה. שמרתי כטיוטה.")
                    }
                    return
                }
                is SendDecision.Change -> {
                    phase(DrivePhase.NONE) // redrafting: not a "לשלוח?" moment
                    draft = redraft(decision.instruction) ?: return
                    misses = 0
                    readBack = true
                }
                SendDecision.Cancel -> {
                    phase(DrivePhase.NONE)
                    if (fromSaved) drafts.saveDraft(messageId, draft, recipient) // refusal never deletes it
                    speak(if (fromSaved) "בסדר, לא נשלח. הטיוטה נשארת שמורה." else "בוטל, לא נשלח.")
                    return
                }
                SendDecision.AskAgain -> { // hesitation or unknown words: never a send
                    misses++
                    if (misses >= MAX_MISSES) {
                        phase(DrivePhase.NONE)
                        drafts.saveDraft(messageId, draft, recipient)
                        speak("לא הבנתי. $kept")
                        return
                    }
                    readBack = false // "לא הבנתי, לשלוח?" (at most twice)
                }
            }
        }
    }

    private suspend fun composeDraft(msg: IncomingMessage, instruction: String): String? {
        val drafted = think { ai.draftReply(msg, instruction) }?.trim()?.takeIf { it.isNotEmpty() }
        if (drafted != null) return drafted
        if (instruction.isNotBlank()) {
            speak("הניסוח האוטומטי לא זמין, אשתמש במה שאמרת.")
            return instruction
        }
        phase(DrivePhase.NO_SIGNAL)
        speak("אין חיבור, לא הצלחתי לנסח תשובה.")
        return null
    }

    // ---------------------------------------------------------------- dictation & records

    private suspend fun dictate() {
        speak("מקשיב.")
        val raw = listen(ListenMode.DICTATION, timeouts.dictationStartMs)
            ?.removeSuffix(".")?.trim()?.removeSuffix("סיימתי")?.trim()
            ?.takeIf { it.isNotEmpty() }
        if (raw == null) {
            speak("לא שמעתי כלום.")
            return
        }
        val r = think { ai.intent(raw, dictation = true) }
        if (r == null) {
            notes.save(Record(RecordType.NOTE, raw, null))
            phase(DrivePhase.NO_SIGNAL)
            speak("אין חיבור. שמרתי את הפתק כמו שהוא.")
            return
        }
        when (r.intent) {
            Intents.NEW_MESSAGE, Intents.NOTE, Intents.REMINDER, Intents.TASK, Intents.TRIP_LOG -> dispatch(r)
            else -> confirmRecord(r.copy(intent = Intents.NOTE, text = r.text ?: raw))
        }
    }

    private suspend fun confirmRecord(r: IntentResult) {
        val type = when (r.intent) {
            Intents.REMINDER -> RecordType.REMINDER
            Intents.TASK -> RecordType.TASK
            Intents.TRIP_LOG -> RecordType.TRIP_LOG
            else -> RecordType.NOTE
        }
        var text = r.text?.takeIf { it.isNotBlank() } ?: run {
            speak("לא שמעתי מה לרשום.")
            return
        }
        var misses = 0
        while (true) {
            // A question, not "רשמתי": nothing is saved until the driver says yes (except notes on silence).
            speak("לשמור ${describeRecord(type, text, r.time)}?")
            val answer = listen(ListenMode.COMMAND, timeouts.confirmMs)
            if (answer == null) {
                // SPEC 2.7: "שמירה אחרי אישור. בפתקים בלבד אפשר להגדיר שמירה אוטומטית". A reminder, task
                // or trip-log entry that is silently kept could ring or land in a list unexpectedly.
                if (type == RecordType.NOTE) {
                    notes.save(Record(type, text, r.time))
                    speak("שמרתי.")
                } else {
                    speak("לא שמעתי אישור, לא שמרתי.")
                }
                return
            }
            when (val cmd = LocalCommands.match(answer)) {
                Command.Yes, Command.Send -> {
                    notes.save(Record(type, text, r.time))
                    speak(savedLine(type, r.time))
                    return
                }
                is Command.Change -> text = cmd.instruction
                Command.No, Command.Cancel, Command.Stop -> {
                    speak("לא נשמר.")
                    return
                }
                Command.Repeat -> Unit
                else -> {
                    if (++misses >= 2) {
                        if (type == RecordType.NOTE) { // same rule: only notes save without a yes
                            notes.save(Record(type, text, r.time))
                            speak("שמרתי, אפשר לערוך אחר כך.")
                        } else {
                            speak("לא הבנתי, לא שמרתי.")
                        }
                        return
                    }
                    speak("לא הבנתי. לשמור? כן או לא.")
                }
            }
        }
    }

    // ---------------------------------------------------------------- wording helpers

    private fun describe(r: IntentResult): String = when (r.intent) {
        Intents.READ_MESSAGES -> "להקריא הודעות"
        Intents.REPLY -> "לענות: ${r.text.orEmpty()}"
        Intents.NEW_MESSAGE -> "הודעה ל${r.contact.orEmpty()}: ${r.text.orEmpty()}"
        Intents.REMINDER -> describeRecord(RecordType.REMINDER, r.text.orEmpty(), r.time)
        Intents.TASK -> describeRecord(RecordType.TASK, r.text.orEmpty(), null)
        Intents.TRIP_LOG -> describeRecord(RecordType.TRIP_LOG, r.text.orEmpty(), null)
        Intents.DND -> "מצב אל תפריע"
        else -> describeRecord(RecordType.NOTE, r.text.orEmpty(), null)
    }

    /**
     * "מה רשמתי היום?" (#28 step 4): today's records, newest first, at most [MAX_READ_RECORDS] read
     * aloud. They are the driver's own words, so reading them while driving is fine; the full list
     * is on the "הרשומות שלי" screen when the car is stopped.
     */
    private suspend fun readTodaysRecords() {
        val today = notes.savedOn(now().toLocalDate())
        if (today.isEmpty()) return speak("היום עוד לא רשמת כלום.")
        val head = if (today.size == 1) "רשמת היום דבר אחד." else "רשמת היום ${today.size} דברים."
        val items = today.take(MAX_READ_RECORDS).joinToString(" ") { describeRecord(it.type, it.text, it.time) + "." }
        val rest = today.size - MAX_READ_RECORDS
        val tail = if (rest > 0) " ועוד $rest. את השאר אפשר לראות במסך הרשומות כשהרכב עומד." else ""
        speak("$head $items$tail")
    }

    /** What the driver hears after a save: a reminder says when it will ring (Beni, 27.11). */
    private fun savedLine(type: RecordType, time: String?): String = when (type) {
        RecordType.REMINDER ->
            if (time.isNullOrBlank()) "שמרתי תזכורת בלי שעה, אז היא לא תצלצל. אפשר לקבוע שעה במסך הרשומות."
            else "קבעתי תזכורת${formatTime(time)}."
        RecordType.TASK -> "הוספתי לרשימה."
        RecordType.TRIP_LOG -> "נרשם ביומן הנסיעות."
        RecordType.NOTE -> "נשמר."
    }

    private fun describeRecord(type: RecordType, text: String, time: String?): String = when (type) {
        RecordType.REMINDER -> "תזכורת${formatTime(time)}: $text"
        RecordType.TASK -> "לרשימה: $text"
        RecordType.TRIP_LOG -> "ביומן הנסיעות: $text"
        RecordType.NOTE -> "פתק: $text"
    }

    private fun formatTime(iso: String?): String {
        if (iso.isNullOrBlank()) return ""
        val t = try {
            LocalDateTime.parse(iso)
        } catch (e: Exception) {
            return " ל$iso"
        }
        val hhmm = "%02d:%02d".format(t.hour, t.minute)
        val today = now().toLocalDate()
        return when (t.toLocalDate()) {
            today -> " להיום ב-$hhmm"
            today.plusDays(1) -> " למחר ב-$hhmm"
            else -> " ל-${t.dayOfMonth}/${t.monthValue} ב-$hhmm"
        }
    }

    private fun wordCount(s: String) = s.trim().split(Regex("\\s+")).count { it.isNotEmpty() }

    private fun firstWords(s: String, n: Int) =
        s.trim().split(Regex("\\s+")).take(n).joinToString(" ") + "..."

    // ---------------------------------------------------------------- I/O with state reporting

    /** Said "no reception" in this dialog already: don't repeat it at every question. */
    private var toldNoSignal = false

    private suspend fun session(block: suspend () -> Unit) {
        toldNoSignal = false
        try {
            block()
        } finally {
            phase(DrivePhase.NONE)
            state.onStateChange(VoiceState.IDLE)
        }
    }

    /** What the drive screen shows besides the orb. Reported on change only; never content. */
    private var phase = DrivePhase.NONE

    private fun phase(p: DrivePhase) {
        if (p == phase) return
        phase = p
        state.onPhase(p)
    }

    /** Set when the driver was heard; the next spoken reply closes the measurement. */
    private var heardAt: Long? = null
    private var recognitionMs: Long = 0

    private suspend fun speak(text: String) {
        heardAt?.let { start ->
            val ms = recognitionMs + (elapsed() - start)
            heardAt = null
            latency?.record(ms)
            log.log("⏱ reply after ${ms}ms (stt ${recognitionMs}ms)")
        }
        state.onStateChange(VoiceState.SPEAKING)
        log.log("🔊 speaking (${text.length} chars)")
        transcript.line("🔊 $text")
        lastSpoken = text
        speaker.say(text)
    }

    private suspend fun listen(mode: ListenMode, timeoutMs: Long): String? {
        state.onStateChange(VoiceState.LISTENING)
        val heard = try {
            ears.listen(mode, timeoutMs)?.trim()?.takeIf { it.isNotEmpty() }
        } catch (e: SpeechUnavailableException) {
            log.log("📵 speech recognition unavailable")
            phase(DrivePhase.NO_SIGNAL)
            if (!toldNoSignal) {
                toldNoSignal = true
                speak("אין קליטה כרגע, אני לא שומעת אותך. נסה שוב בעוד רגע.")
            }
            null // like silence: never approves anything (rule 5)
        }
        if (heard != null && phase == DrivePhase.NO_SIGNAL) phase(DrivePhase.NONE) // reception is back
        log.log(if (heard == null) "🎤 silence" else "🎤 heard (${heard.length} chars)")
        if (heard != null) {
            heardAt = elapsed()
            recognitionMs = ears.lastRecognitionMs
        } else {
            heardAt = null // silence: no driver turn to measure
        }
        transcript.line("🎤 ${heard ?: "(שקט)"}")
        return heard
    }

    private suspend fun <T> think(block: suspend () -> T): T? = coroutineScope {
        state.onStateChange(VoiceState.THINKING)
        // Weak reception: after slowHintMs say one short line instead of a long silence. If it has
        // started, let it finish (no cut-off words); if not, cancel it.
        var hintStarted = false
        val hint = launch {
            delay(timeouts.slowHintMs)
            hintStarted = true
            log.log("🐢 slow network")
            speaker.say("רגע, הקליטה איטית.")
        }
        val result = try {
            block()
        } catch (e: CancellationException) {
            hint.cancel()
            throw e
        } catch (e: Exception) {
            // Type only: messages (e.g. kotlinx.serialization) can quote the proxy's reply (rule 1).
            log.log("⚠️ AI: ${e::class.simpleName}")
            null
        }
        if (hintStarted) hint.join() else hint.cancel()
        state.onStateChange(VoiceState.THINKING)
        result
    }
}
