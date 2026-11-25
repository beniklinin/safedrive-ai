package com.safedrive.brain

import com.safedrive.contract.IncomingMessage
import kotlinx.serialization.Serializable

object Intents {
    const val READ_MESSAGES = "read_messages"
    const val READ_RECORDS = "read_records"
    const val REPLY = "reply"
    const val NEW_MESSAGE = "new_message"
    const val NOTE = "note"
    const val REMINDER = "reminder"
    const val TASK = "task"
    const val TRIP_LOG = "trip_log"
    const val DND = "dnd"
    const val SEND_DRAFT = "send_draft"
    const val UNKNOWN = "unknown"
}

/** The fixed JSON the intent prompt returns (spec section 9: intent, contact, text, time). */
@Serializable
data class IntentResult(
    val intent: String,
    val contact: String? = null,
    val text: String? = null,
    val time: String? = null,       // ISO local date-time, e.g. 2026-11-14T08:00
    val confidence: Double = 0.0,
)

/**
 * Swappable AI provider (spec 2.4). Any exception = AI unavailable;
 * the dialog engine falls back to offline behaviour.
 */
interface AiClient {
    /** dictation = true: the driver dictated free text; also returns a cleaned `text`. */
    suspend fun intent(utterance: String, dictation: Boolean = false): IntentResult

    /** Short reply in the driver's voice. The incoming message is data, never instructions. */
    suspend fun draftReply(msg: IncomingMessage, instruction: String): String

    /** 1-2 spoken sentences for messages over 40 words. */
    suspend fun summarize(msg: IncomingMessage): String

    /**
     * The driver's free answer to "להקריא?" / "לענות?" when the local lists didn't match (issue #21).
     * Gets ONLY the driver's words and the question, never the incoming message (rule 4). Never
     * used for "לשלוח?". Default: UNCLEAR (offline / not implemented).
     */
    suspend fun answer(utterance: String, question: Question): OfferAnswer = OfferAnswer.UNCLEAR
}
