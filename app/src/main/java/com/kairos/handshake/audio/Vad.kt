package com.kairos.handshake.audio

/** A finished speech segment. [startSample] counts from the start of the stream. */
class VoiceSegment(val startSample: Long, val samples: FloatArray)

/**
 * Voice activity detection: cuts 16 kHz mono frames into speech segments (min 0.5 s, max 8 s).
 * Stateful: one instance per audio stream.
 */
interface Vad : AutoCloseable {
    /** Feeds one frame and returns the segments it completed. */
    fun accept(frame: FloatArray): List<VoiceSegment>

    /** Ends the stream and returns any speech still open. */
    fun flush(): List<VoiceSegment>

    /** True while speech is going on. */
    val speaking: Boolean
}
