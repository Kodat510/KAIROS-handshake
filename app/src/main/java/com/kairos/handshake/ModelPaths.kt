package com.kairos.handshake

import java.io.File

/** One model file: its path under models/ and the SHA-256 it must have before the app uses it. */
data class ModelFile(val path: String, val sha256: String)

/**
 * A model pack: the unit that is bundled, imported from a zip, or sent phone to phone.
 * [approxMb] is for display only. The app checks every file against [ModelFile.sha256] compiled in here,
 * never against a hash that came with the pack, so a tampered pack cannot be installed.
 */
enum class Pack(val id: String, val approxMb: Int, val files: List<ModelFile>) {
    CORE(
        "core", 27,
        listOf(
            ModelFile(ModelPaths.VAD, "9e2449e1087496d8d4caba907f23e0bd3f78d91fa552479bb9c23ac09cbb1fd6"),
            ModelFile(ModelPaths.SPEAKER, "ce2c5db3fb2c438f1d58de35577c951bc27ea0d41ef74968de4a480a1a59e39b"),
        ),
    ),
    ENGLISH(
        "en", 126,
        listOf(
            ModelFile(ModelPaths.ASR_EN_MODEL, "9177a9146cf32ee0cc8152276ef95116f312018d316be37ccf57f7efea81fc1a"),
            ModelFile(ModelPaths.ASR_EN_TOKENS, "450e56bd2f036fe5b6aa821865838cc5aa9d8b0106134ce9a9ba0664abe6cd10"),
        ),
    ),
    HINDI(
        "hi", 189,
        listOf(
            ModelFile(ModelPaths.asr("hi").model, "915c71e04dd7e5378a4057fdebb252b3a587188e4e99db6d7ce0909ad5ad05fa"),
            ModelFile(ModelPaths.asr("hi").tokens, ModelPaths.INDIC_TOKENS_SHA),
        ),
    ),
    TAMIL(
        "ta", 189,
        listOf(
            ModelFile(ModelPaths.asr("ta").model, "abb7b59d706b8d27ba3fb5e5e3db7671c9e1a09bf7bc6122de507c60030e65fb"),
            ModelFile(ModelPaths.asr("ta").tokens, ModelPaths.INDIC_TOKENS_SHA),
        ),
    ),
    KANNADA(
        "kn", 189,
        listOf(
            ModelFile(ModelPaths.asr("kn").model, "b226ce7e4ea35b0dd66991964bd00e011b6b14b0fcdf4f7d1cccd777781c94dc"),
            ModelFile(ModelPaths.asr("kn").tokens, ModelPaths.INDIC_TOKENS_SHA),
        ),
    ),
    LLM(
        "llm", 284,
        listOf(ModelFile(ModelPaths.LLM, "67ca5996bc3d2d4c2f2247275679cdde083d164398be24c404a1ef7273ba671c")),
    ),
    ;

    companion object {
        fun byId(id: String): Pack? = entries.firstOrNull { it.id == id }

        /** The catalogue entry for a path, or null for a file the app does not know. */
        fun fileFor(path: String): ModelFile? = entries.flatMap { it.files }.firstOrNull { it.path == path }
    }
}

/**
 * The only place that knows model file names.
 *
 * Layout under models/ (repo root, filled by scripts/fetch_models.sh), the same on the phone in filesDir/models/:
 *   vad/silero_vad.onnx, speaker/speaker.onnx                      core pack (in every APK)
 *   asr-en/model.int8.onnx, asr-en/tokens.txt                      English speech pack
 *   asr-hi/, asr-ta/, asr-kn/: model.int8.onnx, tokens.txt         Hindi, Tamil, Kannada speech packs
 *   llm/functiongemma-270m.litertlm                                LLM pack
 */
object ModelPaths {
    const val DIR = "models"

    const val VAD = "vad/silero_vad.onnx"
    const val SPEAKER = "speaker/speaker.onnx"
    const val ASR_EN_MODEL = "asr-en/model.int8.onnx"
    const val ASR_EN_TOKENS = "asr-en/tokens.txt"
    const val LLM = "llm/functiongemma-270m.litertlm"
    const val INDIC_TOKENS_SHA = "ee60967630213f31951817ac8b402b92ec18cce80718a24a49b388e56672dfb2"

    data class AsrFiles(val model: String, val tokens: String)

    /** IndicConformer files for a language code: hi, ta or kn. */
    fun asr(lang: String) = AsrFiles("asr-$lang/model.int8.onnx", "asr-$lang/tokens.txt")

    /** A getter, not a stored list, so the Pack and ModelPaths initialisers never wait on each other. */
    val all: List<String> get() = Pack.entries.flatMap { p -> p.files.map { it.path } }

    fun root(filesDir: File): File = File(filesDir, DIR)

    fun file(filesDir: File, relative: String): File = File(root(filesDir), relative)

    /** Path inside the APK's assets, used only for the release first-run copy. */
    fun asset(relative: String): String = "$DIR/$relative"
}
