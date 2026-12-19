package com.kairos.handshake.extract

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.ZoneId
import java.time.ZonedDateTime

class DateParserTest {
    // Wednesday 16 Dec 2026, 10:00 IST.
    private val now = ZonedDateTime.of(2026, 12, 16, 10, 0, 0, 0, ZoneId.of("Asia/Kolkata"))

    private fun at(phrase: String) = DateParser.parse(phrase, now)

    @Test fun nowIsAWednesday() = assertEquals(DayOfWeek.WEDNESDAY, now.dayOfWeek)

    @Test fun relativeDays() {
        assertEquals(16, at("today")!!.at.dayOfMonth)
        assertEquals(17, at("tomorrow")!!.at.dayOfMonth)
        assertEquals(17, at("kal")!!.at.dayOfMonth)
        assertEquals(18, at("parso")!!.at.dayOfMonth)
        assertEquals(18, at("day after tomorrow")!!.at.dayOfMonth)
    }

    @Test fun kalIsNotTomorrowForAPastVerb() = assertNull(DateParser.parse("kal", now, futureVerb = false))

    @Test fun dayOnlyIsEndOfDayWithoutClockTime() {
        val due = at("tomorrow")!!
        assertEquals(21, due.at.hour)
        assertFalse(due.clockTime)
    }

    @Test fun weekdays() {
        assertEquals(18, at("by Friday")!!.at.dayOfMonth)
        assertEquals(21, at("monday")!!.at.dayOfMonth)
        assertEquals(16, at("by wednesday")!!.at.dayOfMonth)
        assertEquals(23, at("wednesday")!!.at.dayOfMonth)
    }

    @Test fun clockTimes() {
        val five = at("5 pm")!!
        assertEquals(17, five.at.hour)
        assertTrue(five.clockTime)
        assertEquals(16, five.at.dayOfMonth)
        assertEquals(17 to 30, at("tomorrow 5:30 pm")!!.let { it.at.hour to it.at.minute })
        assertEquals(17, at("kal 5 baje")!!.at.hour)
        assertEquals(17, at("kal 5 baje")!!.at.dayOfMonth)
        assertEquals(9, at("9 am")!!.at.hour)
    }

    @Test fun passedTimeMovesToTomorrow() = assertEquals(17, at("8 am")!!.at.dayOfMonth)

    @Test fun partsOfDay() {
        assertEquals(18, at("evening")!!.at.hour)
        assertEquals(20, at("tonight")!!.at.hour)
        assertFalse(at("tonight")!!.clockTime)
        assertEquals(17 to 9, at("tomorrow morning")!!.let { it.at.dayOfMonth to it.at.hour })
    }

    @Test fun durations() {
        assertEquals(12, at("in 2 hours")!!.at.hour)
        assertEquals(10 to 30, at("in 30 minutes")!!.let { it.at.hour to it.at.minute })
    }

    @Test fun unknownIsNull() {
        assertNull(at("soon"))
        assertNull(at(""))
        assertNull(DateParser.parse(null, now))
    }
}
