package com.kairos.handshake.extract

enum class RuleDecision { PROMISE, REJECTED, NONE }

data class RuleResult(
    val decision: RuleDecision,
    /** The phrase that decided it, as written in the lists below. */
    val phrase: String? = null,
    /** The verb comes last (Hinglish, Hindi, Tamil, Kannada): the item is the text before it. */
    val hinglish: Boolean = false,
)

/**
 * First pass: does a sentence contain a firm promise? Lists are data; reject wins over accept.
 * English phrases match as whole phrases. Hinglish endings also match glued to a verb stem
 * ("bhejdunga"), because ASR often writes them as one word. Hindi, Tamil and Kannada lists live in
 * [IndicRules] and apply when the owner speaks that language; English and Hinglish always apply.
 */
object PromiseRules {
    val ENGLISH_ACCEPT = listOf(
        "i'll", "i will", "i am going to", "i'm going to", "let me", "i can do",
        "i'll get", "i'll send", "i'll bring", "i'll finish",
    )

    val HINGLISH_ACCEPT = listOf(
        "dunga", "dungi", "doonga", "karunga", "karungi", "la dunga", "bhej dunga", "de dunga",
        "kar dunga", "le aaunga", "le aunga", "kar deta hoon",
    )

    val REJECT = listOf(
        "dekhta hoon", "dekhte hain", "try karunga", "maybe", "i'll try", "i might", "let's see", "shayad",
        // Soft phrasings that start like a promise but are not one.
        "let me see", "let me think", "i'll think", "i will try",
    )

    fun check(sentence: String, lang: Lang = Lang.ENGLISH): RuleResult {
        val text = Text.normalize(sentence)
        if (text.isEmpty()) return RuleResult(RuleDecision.NONE)
        val native = IndicRules.of(lang)
        (REJECT + native?.reject.orEmpty()).firstOrNull { matches(text, it) }?.let { return RuleResult(RuleDecision.REJECTED, it) }
        if (native != null) {
            native.accept.sortedByDescending { it.length }.firstOrNull { matches(text, it) }
                ?.let { return RuleResult(RuleDecision.PROMISE, it, hinglish = true) }
            native.acceptEndings.sortedByDescending { it.length }.firstOrNull { Text.endingRegex(it).containsMatchIn(text) }
                ?.let { return RuleResult(RuleDecision.PROMISE, it, hinglish = true) }
        }
        // Longest phrase first, so "i'll bring" wins over "i'll" and "la dunga" over "dunga".
        ENGLISH_ACCEPT.sortedByDescending { it.length }.firstOrNull { matches(text, it) }
            ?.let { return RuleResult(RuleDecision.PROMISE, it) }
        HINGLISH_ACCEPT.sortedByDescending { it.length }.firstOrNull { matchesEnding(text, it) }
            ?.let { return RuleResult(RuleDecision.PROMISE, it, hinglish = true) }
        return RuleResult(RuleDecision.NONE)
    }

    private fun matches(text: String, phrase: String) = Text.phraseRegex(phrase).containsMatchIn(text)

    private fun matchesEnding(text: String, ending: String): Boolean =
        matches(text, ending) || (!ending.contains(' ') && Text.endingRegex(ending).containsMatchIn(text))
}
