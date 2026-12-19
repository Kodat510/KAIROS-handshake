package com.kairos.handshake.audio

/** Speech to text for one kept segment. The caller keeps the text in memory only, for at most 30 s. */
interface Asr : AutoCloseable {
    fun transcribe(samples: FloatArray): String
}
