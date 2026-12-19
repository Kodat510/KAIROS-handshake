package com.kairos.handshake.extract

import java.time.ZonedDateTime

enum class FieldSource { LLM, RULES }

/** Who, what, when for one promise. [owner] is "me" or a roster name. */
data class DealFields(
    val owner: String,
    val item: String,
    val duePhrase: String?,
    val due: Due?,
    val source: FieldSource,
)

data class Extraction(
    val sentence: String,
    val rules: RuleResult,
    /** Null when the rules found no promise, or nothing usable was left. */
    val fields: DealFields?,
    val llmMs: Long = 0,
    val totalMs: Long = 0,
)

/**
 * Rules first; only a sentence that passes them reaches the LLM. The LLM's `create_deal` arguments are
 * validated here; anything invalid or missing falls back to rules: item = text after the promise verb,
 * due phrase = any time word in the sentence.
 */
class Extractor(
    private val llm: LlmExtractor?,
    private val now: () -> ZonedDateTime = ZonedDateTime::now,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    /** FunctionGemma only reads English; Hindi, Tamil and Kannada cards come from the rules. */
    suspend fun extract(sentence: String, rosterNames: List<String>, lang: Lang = Lang.ENGLISH): Extraction {
        val t0 = clock()
        val rules = PromiseRules.check(sentence, lang)
        if (rules.decision != RuleDecision.PROMISE) return Extraction(sentence, rules, null, totalMs = clock() - t0)
        if (lang != Lang.ENGLISH) {
            return Extraction(sentence, rules, fallback(sentence, rules, rosterNames, lang), totalMs = clock() - t0)
        }

        val tLlm = clock()
        val call = runCatching { llm?.createDeal(sentence, rosterNames) }.getOrNull()
        val llmMs = clock() - tLlm
        val fromLlm = call?.let { validate(it, sentence, rosterNames) }
        val fields = fromLlm ?: fallback(sentence, rules, rosterNames)
        return Extraction(sentence, rules, fields, llmMs = llmMs, totalMs = clock() - t0)
    }

    private fun validate(call: DealCall, sentence: String, rosterNames: List<String>): DealFields? {
        val text = Text.normalize(sentence)
        val item = cleanItem(call.item, rosterNames)
        // The item must come from the sentence: at least one of its words was said.
        val said = item.split(' ').any { it.length > 2 && Text.phraseRegex(it).containsMatchIn(text) }
        if (item.isEmpty() || item.length > MAX_ITEM || !said) return null
        val owner = call.owner.trim().let { o ->
            if (o.equals("me", ignoreCase = true)) "me" else rosterNames.firstOrNull { it.equals(o, ignoreCase = true) } ?: "me"
        }
        val phrase = call.duePhrase.trim().takeIf { it.isNotEmpty() && text.contains(Text.normalize(it)) }
            ?: timePhrase(sentence)
        return DealFields(owner, withVerb(item, text), phrase, DateParser.parse(phrase, now()), FieldSource.LLM)
    }

    private fun fallback(sentence: String, rules: RuleResult, rosterNames: List<String>, lang: Lang = Lang.ENGLISH): DealFields? {
        val text = Text.normalize(sentence)
        val phrase = rules.phrase ?: return null
        val raw = if (rules.hinglish) {
            // Hinglish, Hindi, Tamil and Kannada put the object before the verb: "kal motor driver la dunga".
            val at = Text.wordStart(text, phrase).takeIf { it >= 0 } ?: return null
            text.substring(0, at)
        } else {
            val match = Text.phraseRegex(phrase).find(text) ?: return null
            // After a bare "i will" the verb is still there: "send you the notes".
            text.substring(match.range.last + 1).trim().split(' ')
                .let { words -> if (words.firstOrNull() in ACTION_VERBS) words.drop(1) else words }
                .joinToString(" ")
        }
        val item = cleanItem(raw, rosterNames, lang)
        if (item.isEmpty()) return null
        val due = listOfNotNull(IndicRules.timePhrase(text, lang), timePhrase(sentence)).joinToString(" ").ifEmpty { null }
        return DealFields("me", if (rules.hinglish) item else withVerb(item, text), due, DateParser.parse(due, now()), FieldSource.RULES)
    }

    /**
     * The card reads "Arun will bring the motor driver": puts back the action verb said just before the
     * item ("send you the notes" gives "send the notes"), looking at most three words back.
     */
    private fun withVerb(item: String, text: String): String {
        if (item.substringBefore(' ') in ACTION_VERBS) return item
        val at = Text.phraseRegex(item).find(text)?.range?.first ?: return item
        val verb = text.substring(0, at).trim().split(' ').takeLast(VERB_LOOKBACK).lastOrNull { it in ACTION_VERBS }
        return if (verb == null) item else "$verb $item"
    }

    /** Drops time words, pronouns and names around the item: "you the notes tonight" becomes "the notes". */
    private fun cleanItem(raw: String, rosterNames: List<String>, lang: Lang = Lang.ENGLISH): String {
        var item = " ${Text.normalize(raw)} "
        val native = IndicRules.of(lang)
        val drop = DateParser.TIME_WORDS + FILLER + rosterNames.map { Text.normalize(it) } +
            native?.timeWords?.keys.orEmpty() + native?.filler.orEmpty() +
            listOf("by", "at", "on", "before", "until", "in the")
        drop.sortedByDescending { it.length }.forEach { word ->
            item = item.replace(Text.phraseRegex(word), " ")
        }
        item = item.replace(Regex("\\b\\d{1,2}(:\\d{2})?\\s*(am|pm|baje)?\\b"), " ")
        return item.replace(Regex("\\s+"), " ").trim().removePrefix("to ").removeSuffix(" to").trim()
    }

    private fun timePhrase(sentence: String): String? {
        val text = Text.normalize(sentence)
        val words = DateParser.TIME_WORDS.filter { Text.phraseRegex(it).containsMatchIn(text) }
        val clock = Regex("\\b\\d{1,2}(:\\d{2})?\\s*(am|pm|baje)\\b").find(text)?.value
        return (words + listOfNotNull(clock)).joinToString(" ").ifEmpty { null }
    }

    private companion object {
        const val MAX_ITEM = 80
        const val VERB_LOOKBACK = 3
        val ACTION_VERBS = setOf(
            "bring", "send", "get", "finish", "give", "do", "make", "share", "return", "pay", "buy", "fix",
            "email", "mail", "print", "fetch", "carry", "drop", "write", "complete", "submit", "lend",
        )
        val FILLER = listOf(
            "you", "u", "for you", "to you", "your", "it for you", "main", "mai", "mein", "tujhe", "tumhe", "aapko",
            "tere liye", "aapke liye", "de", "la", "le", "bhej", "kar", "do", "please", "okay", "ok", "yeah", "sure",
        )
    }
}
