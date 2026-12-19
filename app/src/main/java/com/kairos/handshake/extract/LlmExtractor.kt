package com.kairos.handshake.extract

/** Arguments of one `create_deal` call, before validation. */
data class DealCall(val owner: String, val item: String, val duePhrase: String)

/**
 * Field extraction with an on-device LLM and one tool, `create_deal(owner, item, due_phrase)`.
 * The model can only produce these arguments; it never triggers any other action.
 */
interface LlmExtractor : AutoCloseable {
    /** The model's `create_deal` call for [sentence], or null if it made none or failed. */
    suspend fun createDeal(sentence: String, rosterNames: List<String>): DealCall?
}
