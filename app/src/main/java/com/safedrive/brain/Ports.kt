package com.safedrive.brain

import com.safedrive.contract.IncomingMessage

/**
 * [endSilenceMs]: how long a pause ends the utterance (spec 2.3: ~1.5 s commands, ~2.5 s dictation).
 * [maxMs]: hard cap for one listen once the driver has started speaking (15 s for an answer or
 * command; spec 2.7: up to 3 minutes per dictated note).
 */
enum class ListenMode(val endSilenceMs: Long, val maxMs: Long) {
    COMMAND(1_500, 15_000),
    DICTATION(2_500, 180_000),
}

/** Text-to-speech. say() suspends until the utterance finished (or was stopped). */
interface Speaker {
    suspend fun say(text: String)
    fun stop()
}

/**
 * Speech-to-text. [timeoutMs] is how long to wait for the driver to START speaking; once speech
 * has begun, the recognizer may finish up to [ListenMode.maxMs]. Returns null on silence / no
 * speech / timeout (silence never approves anything).
 */
interface Ears {
    /** @throws SpeechUnavailableException when recognition itself is down (no network for STT). */
    suspend fun listen(mode: ListenMode, timeoutMs: Long): String?

    /** ms from the end of the driver's speech to the transcript, for the last listen; 0 if unknown. */
    val lastRecognitionMs: Long get() = 0
}

/**
 * Speech recognition can't work right now (e.g. no reception in the car: the recognizer needs the
 * network for Hebrew). Different from silence: the driver should hear why nothing happens.
 */
class SpeechUnavailableException : java.io.IOException("speech recognition unavailable")

/** A reply that was composed but not sent. In memory only (security rule 1). */
data class Draft(val messageId: String, val recipient: String, val text: String, val savedAt: Long)

interface DraftStore {
    /** Saves (or replaces) the draft answering [messageId]. "new:<contact>" ids are new conversations. */
    fun saveDraft(messageId: String, text: String, recipient: String = "")

    /** Newest draft that answers a received message (not a "new:" conversation), or null. Issue #25. */
    fun latestReplyDraft(): Draft? = null

    fun removeDraft(messageId: String) {}
}

enum class RecordType { NOTE, REMINDER, TASK, TRIP_LOG }

/** A dictated record (spec 2.7). time = ISO local date-time, reminders only. */
data class Record(val type: RecordType, val text: String, val time: String?)

interface NoteStore {
    fun save(record: Record)

    /** Records saved on [day] (local time), newest first: for "מה רשמתי היום?" (#28 step 4). */
    fun savedOn(day: java.time.LocalDate): List<Record> = emptyList()
}

/**
 * Diagnostic log that may reach Logcat. Ids, states and sizes only: never message text, sender
 * names or what the driver said (CLAUDE.md security rule 1).
 */
fun interface DialogLog {
    fun log(line: String)
}

/**
 * The spoken dialog itself (what was read aloud and heard), for on-screen display only.
 * Implementations keep it in memory: never Logcat, disk, crash reports or analytics.
 */
fun interface Transcript {
    fun line(text: String)
}

/** Prototype storage. Room replaces this in the notes stage ("הרשומות שלי"). */
class InMemoryStores(private val now: () -> Long = System::currentTimeMillis) : DraftStore, NoteStore {
    /** Every save, in order (id to text): what tests assert on. */
    val drafts = mutableListOf<Pair<String, String>>()
    val records = mutableListOf<Record>()

    /** The current draft per message id. */
    private val current = LinkedHashMap<String, Draft>()

    override fun saveDraft(messageId: String, text: String, recipient: String) {
        drafts += messageId to text
        current.remove(messageId) // re-insert: newest last, also on equal timestamps
        current[messageId] = Draft(messageId, recipient, text, now())
    }

    override fun latestReplyDraft(): Draft? =
        current.values.filterNot { it.messageId.startsWith("new:") }.lastOrNull()

    override fun removeDraft(messageId: String) {
        current.remove(messageId)
    }

    override fun save(record: Record) {
        records += record
    }

    /** Test double: no timestamps here, so every record counts as "today", newest first. */
    override fun savedOn(day: java.time.LocalDate): List<Record> = records.reversed()
}

/**
 * The shared contract has no canReply flag. MVP rule: private chats can be answered by voice,
 * groups are only read (spec 2.8 mutes groups by default). Revisit if the contract gains the flag.
 */
val IncomingMessage.canReply: Boolean get() = !isGroup
