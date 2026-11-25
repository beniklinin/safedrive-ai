package com.safedrive.brain.records

import com.safedrive.brain.Record
import com.safedrive.brain.RecordType
import kotlinx.coroutines.flow.StateFlow
import kotlinx.serialization.Serializable

/**
 * A saved record (SPEC 2.7): the driver's OWN dictation, never incoming message content
 * (security rule 1). New-message drafts are not records: they stay in memory.
 */
@Serializable
data class StoredRecord(
    val id: String,
    val type: RecordType,
    val text: String,
    /** ISO local date-time ("2026-11-23T08:00"), reminders only. */
    val time: String? = null,
    /** Epoch millis. */
    val createdAt: Long,
    /** Tasks: ticked off on the "הרשומות שלי" screen. */
    val done: Boolean = false,
)

/** Where records live. The voice flow adds through [add]; the records screen edits and observes. */
interface RecordRepository {
    /** Newest first. */
    val records: StateFlow<List<StoredRecord>>

    fun add(record: Record): StoredRecord

    /** Replaces the record with the same id. Unknown ids are ignored. */
    fun update(record: StoredRecord)

    fun delete(id: String)
}
