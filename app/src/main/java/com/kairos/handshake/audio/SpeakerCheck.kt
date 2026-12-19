package com.kairos.handshake.audio

import kotlin.math.sqrt

/** Speaker embedding for owner voice checks. Compared with [Voice.cosine] against the enrolled average. */
interface SpeakerCheck : AutoCloseable {
    fun embed(samples: FloatArray): FloatArray
}

object Voice {
    fun cosine(a: FloatArray, b: FloatArray): Float {
        require(a.size == b.size) { "embedding sizes differ: ${a.size} vs ${b.size}" }
        var dot = 0.0
        var na = 0.0
        var nb = 0.0
        for (i in a.indices) {
            dot += a[i] * b[i]
            na += a[i] * a[i]
            nb += b[i] * b[i]
        }
        if (na == 0.0 || nb == 0.0) return 0f
        return (dot / (sqrt(na) * sqrt(nb))).toFloat()
    }

    /** Mean of unit-length embeddings, so a loud sample does not outweigh a quiet one. */
    fun average(embeddings: List<FloatArray>): FloatArray {
        require(embeddings.isNotEmpty())
        val out = FloatArray(embeddings.first().size)
        embeddings.forEach { e ->
            require(e.size == out.size)
            val norm = sqrt(e.sumOf { (it * it).toDouble() }).toFloat().takeIf { it > 0f } ?: 1f
            for (i in e.indices) out[i] += e[i] / norm / embeddings.size
        }
        return out
    }
}
