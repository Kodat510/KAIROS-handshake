package com.kairos.handshake.audio

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test

class VoiceTest {
    @Test fun cosineOfSameDirectionIsOne() {
        assertEquals(1f, Voice.cosine(floatArrayOf(1f, 2f, 3f), floatArrayOf(2f, 4f, 6f)), 1e-6f)
    }

    @Test fun cosineOfOrthogonalIsZero() {
        assertEquals(0f, Voice.cosine(floatArrayOf(1f, 0f), floatArrayOf(0f, 3f)), 1e-6f)
    }

    @Test fun cosineOfZeroVectorIsZero() {
        assertEquals(0f, Voice.cosine(floatArrayOf(0f, 0f), floatArrayOf(1f, 1f)), 0f)
    }

    @Test fun averageWeighsEachSampleEqually() {
        // A loud and a quiet sample in different directions average to the diagonal.
        val avg = Voice.average(listOf(floatArrayOf(10f, 0f), floatArrayOf(0f, 0.1f)))
        assertArrayEquals(floatArrayOf(0.5f, 0.5f), avg, 1e-6f)
    }

    @Test fun rmsOfConstantSignal() {
        assertEquals(0.5f, Audio.rms(FloatArray(512) { if (it % 2 == 0) 0.5f else -0.5f }), 1e-6f)
    }
}
