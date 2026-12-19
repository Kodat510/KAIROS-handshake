package com.kairos.handshake.remind

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.OffsetDateTime

class ReminderTimesTest {
    private fun ms(iso: String) = OffsetDateTime.parse(iso).toInstant().toEpochMilli()
    private val now = ms("2026-12-20T08:00+05:30")

    @Test fun clockTimeGetsAnHourBeforeAndAtTime() {
        val t = ReminderScheduler.times("2026-12-20T17:00+05:30", now)
        assertEquals(mapOf(ReminderScheduler.EARLY to ms("2026-12-20T16:00+05:30"), ReminderScheduler.DUE to ms("2026-12-20T17:00+05:30")), t)
    }

    @Test fun dateOnlyRemindsAtNineThatMorning() {
        assertEquals(mapOf(ReminderScheduler.DUE to ms("2026-12-21T09:00+05:30")), ReminderScheduler.times("2026-12-21T21:00+05:30", now))
    }

    @Test fun pastTimesAndNoDateAreSkipped() {
        assertEquals(mapOf(ReminderScheduler.DUE to ms("2026-12-20T08:30+05:30")), ReminderScheduler.times("2026-12-20T08:30+05:30", now))
        assertEquals(emptyMap<Int, Long>(), ReminderScheduler.times("2026-12-19T17:00+05:30", now))
        assertEquals(emptyMap<Int, Long>(), ReminderScheduler.times(null, now))
    }
}
