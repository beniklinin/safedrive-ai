package com.safedrive.brain

/**
 * Answers in the dialog (issue #21, Beni's product decision 2026-11-20): natural language at
 * "להקריא?" / "לענות?", natural but strict and deterministic at "לשלוח?".
 *
 * Kept out of AiClient.kt on purpose: the backend contract test reads every `const val` there as
 * an intent name.
 */

/** Which yes/no question the driver is answering. [wire] = the backend's `context.question`. */
enum class Question(val wire: String) {
    READ("read"),   // "להקריא?"
    REPLY("reply"), // "לענות?"
}

/** Answer to "להקריא?" / "לענות?". Wrong here is harmless: at most a message is read or not. */
enum class OfferAnswer {
    YES,
    NO, // also "later": the message stays in the queue
    UNCLEAR,
    ;

    companion object {
        /** The backend's `answer` value (yes | no | later | unclear); anything else is UNCLEAR. */
        fun fromWire(value: String?): OfferAnswer = when (value) {
            "yes" -> YES
            "no", "later" -> NO
            else -> UNCLEAR
        }
    }
}

/**
 * Decision at "לשלוח?". Made only by [LocalCommands.sendDecision], a fixed local rule: never the
 * LLM (security rules 4 and 5).
 */
sealed interface SendDecision {
    data object Send : SendDecision
    data object Cancel : SendDecision
    data object AskAgain : SendDecision
    data class Change(val instruction: String) : SendDecision
}
