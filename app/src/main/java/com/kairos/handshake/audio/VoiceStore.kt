package com.kairos.handshake.audio

import android.content.Context
import androidx.core.content.edit
import com.kairos.handshake.data.VoiceProfile
import com.kairos.handshake.data.VoiceProfileDao
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** Enrolled owner embedding (Room) and the match threshold (preferences, tuned on the Debug screen). */
class VoiceStore(context: Context, private val dao: VoiceProfileDao) {
    private val prefs = context.getSharedPreferences("voice", Context.MODE_PRIVATE)

    private val _threshold = MutableStateFlow(prefs.getFloat(KEY_THRESHOLD, DEFAULT_THRESHOLD))
    val threshold: StateFlow<Float> = _threshold.asStateFlow()

    fun setThreshold(value: Float) {
        val clamped = value.coerceIn(MIN_THRESHOLD, MAX_THRESHOLD)
        prefs.edit { putFloat(KEY_THRESHOLD, clamped) }
        _threshold.value = clamped
    }

    suspend fun owner(): FloatArray? = dao.get()?.embedding?.let(::decode)

    suspend fun save(embedding: FloatArray, samples: Int) =
        dao.upsert(VoiceProfile(embedding = encode(embedding), samples = samples, createdAt = System.currentTimeMillis()))

    companion object {
        /** Starting point for wespeaker ResNet34 cosine scores; tune per phone on the Debug screen. */
        const val DEFAULT_THRESHOLD = 0.45f
        const val MIN_THRESHOLD = 0.1f
        const val MAX_THRESHOLD = 0.9f
        private const val KEY_THRESHOLD = "threshold"

        fun encode(values: FloatArray): ByteArray =
            ByteBuffer.allocate(values.size * Float.SIZE_BYTES).order(ByteOrder.LITTLE_ENDIAN)
                .apply { asFloatBuffer().put(values) }.array()

        fun decode(bytes: ByteArray): FloatArray {
            val buffer = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).asFloatBuffer()
            return FloatArray(buffer.remaining()).also { buffer.get(it) }
        }
    }
}
