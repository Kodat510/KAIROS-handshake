package com.kairos.handshake.audio

import kotlin.math.sqrt

/** Audio format used everywhere: 16 kHz mono, 512-sample frames (32 ms, the Silero VAD window). */
object Audio {
    const val SAMPLE_RATE = 16_000
    const val FRAME_SAMPLES = 512

    fun millis(samples: Long): Long = samples * 1000 / SAMPLE_RATE

    /** Root mean square level, 0..1 for float PCM. */
    fun rms(samples: FloatArray): Float {
        if (samples.isEmpty()) return 0f
        var sum = 0.0
        for (s in samples) sum += s * s
        return sqrt(sum / samples.size).toFloat()
    }
}
