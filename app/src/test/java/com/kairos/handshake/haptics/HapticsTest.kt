package com.kairos.handshake.haptics

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HapticsTest {
    private val w = Haptics.Waveforms

    @Test fun everyWaveformHasOneAmplitudePerStep() {
        Pattern.entries.forEach { p ->
            assertEquals(p.name, w.timings(p).size, w.amplitudes(p).size)
            assertTrue(p.name, w.amplitudes(p).all { it in 0..255 })
            assertEquals(p.name, 0, w.amplitudes(p).first())
        }
    }

    @Test fun remindKeepsTheHundredMillisecondGapBetweenPulses() {
        val timings = w.timings(Pattern.REMIND)
        val amps = w.amplitudes(Pattern.REMIND)
        // tick, gap, tick, gap, click: three pulses, separated by 100 ms of silence
        assertEquals(3, amps.count { it > 0 })
        assertEquals(listOf(100L, 100L), timings.indices.filter { it > 0 && amps[it] == 0 }.map { timings[it] })
        assertEquals(timings.toList(), w.onOff(Pattern.REMIND).toList())
    }

    @Test fun dealEndsOnTheStrongestStepAndDoneRisesThenFalls() {
        assertEquals(255, w.amplitudes(Pattern.DEAL).last())
        val done = w.amplitudes(Pattern.DONE).drop(1)
        val peak = done.indexOf(done.max())
        assertTrue(done.take(peak + 1).zipWithNext().all { (x, y) -> x < y })
        assertTrue(done.drop(peak).zipWithNext().all { (x, y) -> x > y })
    }

    @Test fun onOffVersionsHaveTheSameLength() {
        Pattern.entries.forEach { p ->
            val full = w.timings(p).sum()
            val onOff = w.onOff(p).sum()
            assertTrue("${p.name}: $full vs $onOff", kotlin.math.abs(full - onOff) <= 50)
        }
    }
}
