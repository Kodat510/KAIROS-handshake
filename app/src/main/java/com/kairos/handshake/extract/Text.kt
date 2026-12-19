package com.kairos.handshake.extract

/** Shared text normalisation for rules and parsing: lower case, straight apostrophes, single spaces. */
internal object Text {
    fun normalize(text: String): String = text
        .lowercase()
        .replace('\u2019', '\'')
        .replace('\u2018', '\'')
        .replace(Regex("[^a-z0-9':\\s]"), " ")
        .replace(Regex("\\s+"), " ")
        .trim()

    /** Whole-phrase match: not inside a longer word. */
    fun phraseRegex(phrase: String): Regex =
        Regex("(?<![a-z'])" + Regex.escape(phrase) + "(?![a-z'])")
}
