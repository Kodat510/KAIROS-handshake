package com.kairos.handshake.extract

import java.time.DayOfWeek
import java.time.LocalTime
import java.time.ZonedDateTime
import java.time.temporal.ChronoUnit

/** A parsed due time. [clockTime] is false for day-only or vague times ("tonight"), which get no early reminder. */
data class Due(val at: ZonedDateTime, val clockTime: Boolean)

/**
 * Turns a due phrase into a time in the device zone: today, tonight, tomorrow, kal (tomorrow, for a future
 * verb), parso, weekday names, "by Friday", "5 pm", "5:30", "evening", "in 2 hours". Unknown gives null.
 */
object DateParser {
    private val WEEKDAYS = mapOf(
        "monday" to DayOfWeek.MONDAY, "mon" to DayOfWeek.MONDAY,
        "tuesday" to DayOfWeek.TUESDAY, "tue" to DayOfWeek.TUESDAY,
        "wednesday" to DayOfWeek.WEDNESDAY, "wed" to DayOfWeek.WEDNESDAY,
        "thursday" to DayOfWeek.THURSDAY, "thu" to DayOfWeek.THURSDAY,
        "friday" to DayOfWeek.FRIDAY, "fri" to DayOfWeek.FRIDAY,
        "saturday" to DayOfWeek.SATURDAY, "sat" to DayOfWeek.SATURDAY,
        "sunday" to DayOfWeek.SUNDAY, "sun" to DayOfWeek.SUNDAY,
    )

    /** Parts of the day, English and Hinglish, with the hour they stand for. */
    private val PARTS_OF_DAY = mapOf(
        "morning" to 9, "subah" to 9, "noon" to 12, "afternoon" to 14, "dopahar" to 14,
        "evening" to 18, "shaam" to 18, "sham" to 18, "night" to 20, "raat" to 20,
    )

    /** Words that make a sentence carry a due time; used by the fallback to find the phrase. */
    val TIME_WORDS: List<String> = listOf(
        "today", "tonight", "tomorrow", "day after tomorrow", "kal", "parso", "aaj", "next week",
    ) + WEEKDAYS.keys + PARTS_OF_DAY.keys

    private val CLOCK = Regex("(?<![0-9])([01]?[0-9]|2[0-3])(?::([0-5][0-9]))?\\s*(am|pm|baje)?(?![0-9])")
    private val IN_DURATION = Regex("in (\\d{1,3}|an?|one|two|three) (minute|minutes|min|mins|hour|hours)")

    fun parse(phrase: String?, now: ZonedDateTime, futureVerb: Boolean = true): Due? {
        if (phrase.isNullOrBlank()) return null
        val text = Text.normalize(phrase)
        if (text.isEmpty()) return null
        fun has(word: String) = Text.phraseRegex(word).containsMatchIn(text)

        IN_DURATION.find(text)?.let { m ->
            val n = when (val v = m.groupValues[1]) { "a", "an", "one" -> 1L; "two" -> 2L; "three" -> 3L; else -> v.toLong() }
            val unit = if (m.groupValues[2].startsWith("h")) ChronoUnit.HOURS else ChronoUnit.MINUTES
            return Due(now.plus(n, unit).truncatedTo(ChronoUnit.MINUTES), clockTime = true)
        }

        var day = when {
            has("day after tomorrow") || has("parso") -> now.toLocalDate().plusDays(2)
            has("tomorrow") || (has("kal") && futureVerb) -> now.toLocalDate().plusDays(1)
            has("today") || has("tonight") || has("aaj") -> now.toLocalDate()
            has("next week") -> now.toLocalDate().plusWeeks(1)
            else -> null
        }
        if (day == null) {
            WEEKDAYS.entries.firstOrNull { has(it.key) }?.let { (_, dow) ->
                val ahead = (dow.value - now.dayOfWeek.value + 7) % 7
                // "by Friday" on a Friday means today; a bare "Friday" on a Friday means next week.
                day = now.toLocalDate().plusDays(if (ahead == 0 && !has("by") && !has("this")) 7L else ahead.toLong())
            }
        }

        var clock: LocalTime? = null
        var exact = false
        CLOCK.findAll(text).firstOrNull { it.groupValues[2].isNotEmpty() || it.groupValues[3].isNotEmpty() || has("at ${it.groupValues[1]}") }
            ?.let { m ->
                var hour = m.groupValues[1].toInt()
                val minute = m.groupValues[2].ifEmpty { "0" }.toInt()
                when (m.groupValues[3]) {
                    "pm" -> if (hour < 12) hour += 12
                    "am" -> if (hour == 12) hour = 0
                    // "5 baje", "at 5": a small hour said casually is afternoon or evening.
                    else -> if (hour in 1..7) hour += 12
                }
                clock = LocalTime.of(hour, minute)
                exact = true
            }
        if (clock == null) {
            PARTS_OF_DAY.entries.firstOrNull { has(it.key) }?.let { clock = LocalTime.of(it.value, 0) }
            if (clock == null && has("tonight")) clock = LocalTime.of(PARTS_OF_DAY.getValue("night"), 0)
        }

        val time = clock
        val date = day
        return when {
            date == null && time == null -> null
            date == null -> {
                // A time alone: today, or tomorrow if it has already passed.
                var at = now.with(time).truncatedTo(ChronoUnit.MINUTES)
                if (!at.isAfter(now)) at = at.plusDays(1)
                Due(at, exact)
            }
            time == null -> Due(date.atTime(END_OF_DAY).atZone(now.zone), clockTime = false)
            else -> Due(date.atTime(time).atZone(now.zone), exact)
        }
    }

    /** Day-only deals are due at the end of the day. */
    private val END_OF_DAY: LocalTime = LocalTime.of(21, 0)
}
