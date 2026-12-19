package com.kairos.handshake.audio

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.isActive

/**
 * Microphone frames: 16 kHz mono PCM 16-bit from the VOICE_RECOGNITION source, as float frames of
 * [Audio.FRAME_SAMPLES]. Nothing is written anywhere: each frame lives only until its consumer drops it.
 * Collect on a dedicated thread: reads block.
 */
class AudioCapture(private val context: Context) {

    fun frames(): Flow<FloatArray> = flow {
        if (context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            throw SecurityException("RECORD_AUDIO not granted")
        }
        val minBuffer = AudioRecord.getMinBufferSize(Audio.SAMPLE_RATE, CHANNEL, ENCODING)
        check(minBuffer > 0) { "16 kHz mono capture not supported" }
        val record = AudioRecord(
            MediaRecorder.AudioSource.VOICE_RECOGNITION,
            Audio.SAMPLE_RATE,
            CHANNEL,
            ENCODING,
            maxOf(minBuffer, Audio.FRAME_SAMPLES * BYTES_PER_SAMPLE * BUFFER_FRAMES),
        )
        try {
            check(record.state == AudioRecord.STATE_INITIALIZED) { "microphone unavailable" }
            record.startRecording()
            val pcm = ShortArray(Audio.FRAME_SAMPLES)
            while (currentCoroutineContext().isActive) {
                var filled = 0
                while (filled < pcm.size) {
                    val n = record.read(pcm, filled, pcm.size - filled)
                    check(n >= 0) { "microphone read failed ($n)" }
                    filled += n
                }
                emit(FloatArray(pcm.size) { pcm[it] / PCM_SCALE })
            }
        } finally {
            if (record.state == AudioRecord.STATE_INITIALIZED) record.stop()
            record.release()
        }
    }

    private companion object {
        const val CHANNEL = AudioFormat.CHANNEL_IN_MONO
        const val ENCODING = AudioFormat.ENCODING_PCM_16BIT
        const val BYTES_PER_SAMPLE = 2
        const val BUFFER_FRAMES = 8
        const val PCM_SCALE = 32768f
    }
}
