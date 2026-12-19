package com.kairos.handshake.extract

/**
 * Shared text normalisation for rules and parsing: lower case, straight apostrophes, single spaces.
 * Letters of every script are kept (Hindi, Tamil and Kannada ASR write their own scripts), with their
 * combining vowel signs.
 */
internal object Text {
    private const val LETTER = "\\p{L}\\p{M}"

    fun normalize(text: String): String = text
        .lowercase()
        .replace('\u2019', '\'')
        .replace('\u2018', '\'')
        .replace(Regex("[^${LETTER}0-9':\\s]"), " ")
        .replace(Regex("\\s+"), " ")
        .trim()
        // English ASR sometimes splits it.
        .replace(Regex("(?<![$LETTER'])to morrow(?![$LETTER'])"), "tomorrow")

    /** Whole-phrase match: not inside a longer word. */
    fun phraseRegex(phrase: String): Regex =
        Regex("(?<![$LETTER'])" + Regex.escape(phrase) + "(?![$LETTER'])")

    /** A word that ends with [ending] and has a stem before it ("bhejdunga", "வருவேன்"). */
    fun endingRegex(ending: String): Regex = Regex("[$LETTER]+" + Regex.escape(ending) + "(?![$LETTER'])")

    /** Where the word holding [phrase] starts, glued stem included; -1 if absent. */
    fun wordStart(text: String, phrase: String): Int =
        Regex("[$LETTER]*" + Regex.escape(phrase) + "(?![$LETTER'])").find(text)?.range?.first ?: -1
}
