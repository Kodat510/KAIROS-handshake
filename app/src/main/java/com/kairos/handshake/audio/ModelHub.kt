package com.kairos.handshake.audio

import com.kairos.handshake.ModelPaths
import kotlinx.coroutines.ExecutorCoroutineDispatcher
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.Executors

/**
 * Loads the speech models from filesDir/models/ and runs each on its own thread.
 * VAD is per stream ([newVad]); speaker and ASR models are loaded once and kept until [release].
 */
class ModelHub(private val filesDir: File) {
    val vadThread: ExecutorCoroutineDispatcher = thread("vad")
    val speakerThread: ExecutorCoroutineDispatcher = thread("speaker")
    val asrThread: ExecutorCoroutineDispatcher = thread("asr")

    private var speaker: SpeakerCheck? = null
    private var asr: Asr? = null

    /** Models listening needs that are not on the phone. */
    fun missing(): List<String> = SPEECH.filterNot { file(it).isFile }

    /** Models voice enrollment needs (the core pack, in every APK) that are not on the phone. */
    fun missingForEnroll(): List<String> = ENROLL.filterNot { file(it).isFile }

    /** A fresh VAD for one stream. Use it only on [vadThread]. */
    fun newVad(): Vad = SherpaVad(file(ModelPaths.VAD))

    suspend fun speaker(): SpeakerCheck = withContext(speakerThread) {
        speaker ?: SherpaSpeakerCheck(file(ModelPaths.SPEAKER)).also { speaker = it }
    }

    suspend fun asr(): Asr = withContext(asrThread) {
        asr ?: SherpaAsr(file(ModelPaths.ASR_EN_MODEL), file(ModelPaths.ASR_EN_TOKENS)).also { asr = it }
    }

    suspend fun release() {
        withContext(speakerThread) { speaker?.close(); speaker = null }
        withContext(asrThread) { asr?.close(); asr = null }
    }

    private fun file(relative: String) = ModelPaths.file(filesDir, relative)

    private fun thread(name: String) = Executors.newSingleThreadExecutor { r ->
        Thread(r, "model-$name").apply { isDaemon = true }
    }.asCoroutineDispatcher()

    companion object {
        val ENROLL = listOf(ModelPaths.VAD, ModelPaths.SPEAKER)
        val SPEECH = ENROLL + listOf(ModelPaths.ASR_EN_MODEL, ModelPaths.ASR_EN_TOKENS)
    }
}
