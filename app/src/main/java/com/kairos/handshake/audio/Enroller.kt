package com.kairos.handshake.audio

import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.withContext
import java.util.concurrent.Executors
import kotlinx.coroutines.asCoroutineDispatcher

/** Records one enrollment sentence and returns its speaker embedding. The audio is zeroed after use. */
class Enroller(private val capture: AudioCapture, private val hub: ModelHub) {
    private val captureThread = Executors.newSingleThreadExecutor { r ->
        Thread(r, "enroll-capture").apply { isDaemon = true }
    }.asCoroutineDispatcher()

    sealed interface Result {
        class Ok(val embedding: FloatArray, val speechMs: Long) : Result
        data object TooShort : Result
    }

    suspend fun record(onLevel: (Float) -> Unit): Result {
        val speaker = hub.speaker()
        val speech = withContext(hub.vadThread) {
            val vad = hub.newVad()
            val parts = ArrayList<FloatArray>()
            try {
                capture.frames().flowOn(captureThread).take(RECORD_FRAMES).collect { frame ->
                    onLevel(Audio.rms(frame))
                    vad.accept(frame).forEach { parts += it.samples }
                    frame.fill(0f)
                }
                vad.flush().forEach { parts += it.samples }
            } finally {
                vad.close()
            }
            val joined = FloatArray(parts.sumOf { it.size })
            var at = 0
            parts.forEach { it.copyInto(joined, at); at += it.size; it.fill(0f) }
            joined
        }
        try {
            if (speech.size < MIN_SPEECH_SAMPLES) return Result.TooShort
            val embedding = withContext(hub.speakerThread) { speaker.embed(speech) }
            return Result.Ok(embedding, Audio.millis(speech.size.toLong()))
        } finally {
            speech.fill(0f)
        }
    }

    companion object {
        const val SENTENCES = 3
        const val RECORD_MS = 4_500L
        private const val RECORD_FRAMES = (RECORD_MS * Audio.SAMPLE_RATE / 1000 / Audio.FRAME_SAMPLES).toInt()
        private const val MIN_SPEECH_SAMPLES = Audio.SAMPLE_RATE * 3 / 2
    }
}
