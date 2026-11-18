package com.safedrive.brain

import com.safedrive.contract.IncomingMessage

/** How long a pause ends the utterance. Spec 2.3: ~1.5 s for commands, ~2.5 s for dictation. */
enum class ListenMode(val endSilenceMs: Long) {
    COMMAND(1_500),
    DICTATION(2_500),
}

/** Text-to-speech. say() suspends until the utterance finished (or was stopped). */
interface Speaker {
    suspend fun say(text: String)
    fun stop()
}

/** Speech-to-text. Returns null on silence / no speech / timeout. */
interface Ears {
    suspend fun listen(mode: ListenMode, timeoutMs: Long): String?
}

interface DraftStore {
    fun saveDraft(messageId: String, text: String)
}

enum class RecordType { NOTE, REMINDER, TASK, TRIP_LOG }

/** A dictated record (spec 2.7). time = ISO local date-time, reminders only. */
data class Record(val type: RecordType, val text: String, val time: String?)

interface NoteStore {
    fun save(record: Record)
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
class InMemoryStores : DraftStore, NoteStore {
    val drafts = mutableListOf<Pair<String, String>>()
    val records = mutableListOf<Record>()

    override fun saveDraft(messageId: String, text: String) {
        drafts += messageId to text
    }

    override fun save(record: Record) {
        records += record
    }
}

/**
 * The shared contract has no canReply flag. MVP rule: private chats can be answered by voice,
 * groups are only read (spec 2.8 mutes groups by default). Revisit if the contract gains the flag.
 */
val IncomingMessage.canReply: Boolean get() = !isGroup
