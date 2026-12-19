package com.kairos.handshake.audio

import com.k2fsa.sherpa.onnx.FeatureConfig
import com.k2fsa.sherpa.onnx.OfflineModelConfig
import com.k2fsa.sherpa.onnx.OfflineNemoEncDecCtcModelConfig
import com.k2fsa.sherpa.onnx.OfflineRecognizer
import com.k2fsa.sherpa.onnx.OfflineRecognizerConfig
import com.k2fsa.sherpa.onnx.SileroVadModelConfig
import com.k2fsa.sherpa.onnx.SpeakerEmbeddingExtractor
import com.k2fsa.sherpa.onnx.SpeakerEmbeddingExtractorConfig
import com.k2fsa.sherpa.onnx.VadModelConfig
import java.io.File
import com.k2fsa.sherpa.onnx.Vad as SherpaVadModel

// sherpa-onnx implementations. Models load from file paths (assetManager = null).

class SherpaVad(model: File) : Vad {
    private val vad = SherpaVadModel(
        assetManager = null,
        config = VadModelConfig(
            sileroVadModelConfig = SileroVadModelConfig(
                model = model.absolutePath,
                threshold = 0.5f,
                minSilenceDuration = 0.5f,
                minSpeechDuration = 0.5f,
                windowSize = Audio.FRAME_SAMPLES,
                maxSpeechDuration = 8f,
            ),
            sampleRate = Audio.SAMPLE_RATE,
            numThreads = 1,
        ),
    )

    override val speaking: Boolean get() = vad.isSpeechDetected()

    override fun accept(frame: FloatArray): List<VoiceSegment> {
        vad.acceptWaveform(frame)
        return drain()
    }

    override fun flush(): List<VoiceSegment> {
        vad.flush()
        return drain()
    }

    private fun drain(): List<VoiceSegment> {
        if (vad.empty()) return emptyList()
        val out = ArrayList<VoiceSegment>(1)
        while (!vad.empty()) {
            val segment = vad.front()
            out += VoiceSegment(segment.start, segment.samples)
            vad.pop()
        }
        return out
    }

    override fun close() = vad.release()
}

class SherpaSpeakerCheck(model: File) : SpeakerCheck {
    private val extractor = SpeakerEmbeddingExtractor(
        assetManager = null,
        config = SpeakerEmbeddingExtractorConfig(model = model.absolutePath, numThreads = 2),
    )

    override fun embed(samples: FloatArray): FloatArray {
        val stream = extractor.createStream()
        try {
            stream.acceptWaveform(samples, Audio.SAMPLE_RATE)
            stream.inputFinished()
            check(extractor.isReady(stream)) { "segment too short for a speaker embedding" }
            return extractor.compute(stream)
        } finally {
            stream.release()
        }
    }

    override fun close() = extractor.release()
}

/** English: NeMo Parakeet TDT-CTC 110M (CTC head), greedy decoding. */
class SherpaAsr(model: File, tokens: File) : Asr {
    private val recognizer = OfflineRecognizer(
        assetManager = null,
        config = OfflineRecognizerConfig(
            featConfig = FeatureConfig(sampleRate = Audio.SAMPLE_RATE, featureDim = 80),
            modelConfig = OfflineModelConfig(
                nemo = OfflineNemoEncDecCtcModelConfig(model = model.absolutePath),
                tokens = tokens.absolutePath,
                numThreads = 2,
            ),
            decodingMethod = "greedy_search",
        ),
    )

    override fun transcribe(samples: FloatArray): String {
        val stream = recognizer.createStream()
        try {
            stream.acceptWaveform(samples, Audio.SAMPLE_RATE)
            recognizer.decode(stream)
            return recognizer.getResult(stream).text.trim()
        } finally {
            stream.release()
        }
    }

    override fun close() = recognizer.release()
}
