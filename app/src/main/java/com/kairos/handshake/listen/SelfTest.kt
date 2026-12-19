package com.kairos.handshake.listen

import android.content.res.AssetManager
import android.util.Log
import com.kairos.handshake.ModelPaths
import com.kairos.handshake.audio.Audio
import com.kairos.handshake.audio.ModelHub
import com.kairos.handshake.audio.SherpaAsr
import com.kairos.handshake.extract.Extractor
import com.kairos.handshake.extract.Lang
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** One bundled clip run through VAD, ASR and extraction. */
data class SelfTestResult(
    val clip: String,
    val lang: Lang,
    val expectPromise: Boolean,
    val said: String,
    val heard: String,
    val decision: String,
    val item: String?,
    val due: String?,
    val segments: Int,
    val asrMs: Long,
    val extractMs: Long,
) {
    val pass: Boolean get() = expectPromise == (item != null)
}

data class SelfTestState(
    val running: Boolean = false,
    val done: Int = 0,
    val total: Int = 0,
    val results: List<SelfTestResult> = emptyList(),
    val skipped: List<String> = emptyList(),
)

/**
 * Debug > Self-test: synthetic clips bundled in assets/selftest (made offline by
 * scripts/make_selftest.sh) go through the same VAD, speech model and extractor as live listening.
 * No microphone, no speaker check (the clips are not the owner's voice). Results stay in memory; each
 * line also goes to logcat under [TAG] so a test run can be collected with adb.
 */
class SelfTest(
    private val assets: AssetManager,
    private val filesDir: File,
    private val hub: ModelHub,
    private val extractor: Extractor,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    private val _state = MutableStateFlow(SelfTestState())
    val state: StateFlow<SelfTestState> = _state.asStateFlow()

    suspend fun run() {
        if (_state.value.running) return
        val clips = assets.open("$DIR/index.tsv").bufferedReader().readLines().filter { it.isNotBlank() }.map { it.split('\t') }
        _state.value = SelfTestState(running = true, total = clips.size)
        val skipped = mutableListOf<String>()
        try {
            clips.groupBy { Lang.of(it[1]) }.forEach { (lang, group) ->
                val files = ModelHub.asrFiles(lang).map { ModelPaths.file(filesDir, it) }
                if (!files.all { it.isFile }) {
                    skipped += lang.code
                    _state.value = _state.value.copy(done = _state.value.done + group.size, skipped = skipped.toList())
                    return@forEach
                }
                val asr = withContext(hub.asrThread) { SherpaAsr(files[0], files[1]) }
                try {
                    group.forEach { (clip, _, expect, said) ->
                        val result = runClip(clip, lang, expect == "promise", said, asr)
                        Log.i(TAG, listOf(result.clip, lang.code, expect, if (result.pass) "PASS" else "FAIL", result.decision, result.heard, result.item ?: "-", result.due ?: "-", result.asrMs, result.extractMs).joinToString("\t"))
                        _state.value = _state.value.copy(done = _state.value.done + 1, results = _state.value.results + result)
                    }
                } finally {
                    withContext(hub.asrThread) { asr.close() }
                }
            }
        } finally {
            val s = _state.value
            Log.i(TAG, "SUMMARY\tpassed=${s.results.count { it.pass }}\tof=${s.results.size}\tskipped=${skipped.joinToString(",")}")
            _state.value = s.copy(running = false)
        }
    }

    private suspend fun runClip(clip: String, lang: Lang, expectPromise: Boolean, said: String, asr: SherpaAsr): SelfTestResult {
        val samples = readWav("$DIR/$clip")
        val segments = withContext(hub.vadThread) {
            hub.newVad().use { vad ->
                val out = ArrayList<FloatArray>()
                var i = 0
                while (i + Audio.FRAME_SAMPLES <= samples.size) {
                    vad.accept(samples.copyOfRange(i, i + Audio.FRAME_SAMPLES)).forEach { out += it.samples }
                    i += Audio.FRAME_SAMPLES
                }
                vad.flush().forEach { out += it.samples }
                out
            }
        }
        val t0 = clock()
        val heard = withContext(hub.asrThread) { segments.joinToString(" ") { asr.transcribe(it) }.trim() }
        val t1 = clock()
        val extraction = extractor.extract(heard, emptyList(), lang)
        val t2 = clock()
        return SelfTestResult(
            clip, lang, expectPromise, said, heard, extraction.rules.decision.name,
            extraction.fields?.item, extraction.fields?.due?.at?.toString(), segments.size, t1 - t0, t2 - t1,
        )
    }

    /** 16-bit mono PCM WAV to floats; finds the data chunk instead of assuming a 44-byte header. */
    private fun readWav(path: String): FloatArray {
        val bytes = assets.open(path).use { it.readBytes() }
        val buf = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        var pos = RIFF_HEADER
        while (pos + CHUNK_HEADER <= bytes.size) {
            val id = String(bytes, pos, 4, Charsets.US_ASCII)
            val size = buf.getInt(pos + 4)
            if (id == "data") {
                val n = minOf(size, bytes.size - pos - CHUNK_HEADER) / 2
                return FloatArray(n) { buf.getShort(pos + CHUNK_HEADER + it * 2) / PCM_SCALE }
            }
            pos += CHUNK_HEADER + size + (size and 1)
        }
        return FloatArray(0)
    }

    companion object {
        const val TAG = "HandshakeSelfTest"
        private const val DIR = "selftest"
        private const val RIFF_HEADER = 12
        private const val CHUNK_HEADER = 8
        private const val PCM_SCALE = 32768f
    }
}
