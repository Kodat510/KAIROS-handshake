package com.kairos.handshake

import java.io.File

/**
 * The only place that knows model file names.
 *
 * Layout under models/ (repo root, filled by scripts/fetch_models.sh):
 *   vad/silero_vad.onnx
 *   speaker/speaker.onnx
 *   asr-en/model.int8.onnx, asr-en/tokens.txt
 *   asr-hi/model.int8.onnx, asr-hi/tokens.txt
 *   llm/functiongemma-270m.litertlm
 *
 * On the phone the same tree lives in filesDir/models/. Debug builds get it from
 * scripts/push_models.sh; release builds copy it from assets/models/ on first run.
 */
object ModelPaths {
    const val DIR = "models"

    const val VAD = "vad/silero_vad.onnx"
    const val SPEAKER = "speaker/speaker.onnx"
    const val ASR_EN_MODEL = "asr-en/model.int8.onnx"
    const val ASR_EN_TOKENS = "asr-en/tokens.txt"
    const val ASR_HI_MODEL = "asr-hi/model.int8.onnx"
    const val ASR_HI_TOKENS = "asr-hi/tokens.txt"
    const val LLM = "llm/functiongemma-270m.litertlm"

    /** Needed for English listening and extraction (must-haves). */
    val required: List<String> = listOf(VAD, SPEAKER, ASR_EN_MODEL, ASR_EN_TOKENS, LLM)

    /** Should-have (Hindi, M6). */
    val optional: List<String> = listOf(ASR_HI_MODEL, ASR_HI_TOKENS)

    val all: List<String> = required + optional

    fun root(filesDir: File): File = File(filesDir, DIR)

    fun file(filesDir: File, relative: String): File = File(root(filesDir), relative)

    fun missing(filesDir: File): List<String> = required.filterNot { file(filesDir, it).isFile }

    /** Path inside the APK's assets, used only for the release first-run copy. */
    fun asset(relative: String): String = "$DIR/$relative"
}
