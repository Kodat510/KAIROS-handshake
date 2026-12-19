package com.kairos.handshake.listen

import com.kairos.handshake.audio.Audio
import com.kairos.handshake.audio.AudioCapture
import com.kairos.handshake.audio.ModelHub
import com.kairos.handshake.audio.Voice
import com.kairos.handshake.audio.VoiceStore
import com.kairos.handshake.link.Phase
import com.kairos.handshake.link.Speaking
import com.kairos.handshake.link.TableSession
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.Executors

enum class ListenStatus { IDLE, LOADING, LISTENING, PAUSED }

enum class ListenProblem { MODELS_MISSING, NOT_ENROLLED, MIC_DENIED, FAILED }

data class ListenState(
    val status: ListenStatus = ListenStatus.IDLE,
    val problem: ListenProblem? = null,
    val detail: String? = null,
    /** Live microphone level, 0..1. */
    val level: Float = 0f,
    val vadSpeaking: Boolean = false,
    val lastScore: Float? = null,
    val lastDecision: SegmentDecision? = null,
    val lastDecisionAt: Long = 0,
    /** Last recognised sentence. Cleared after [ListenPipeline.TEXT_TTL_MS]. */
    val lastText: String? = null,
    val segmentMs: Long = 0,
    val speakerMs: Long = 0,
    val asrMs: Long = 0,
    /** From the end of the sentence to its text. */
    val endToTextMs: Long = 0,
    val kept: Int = 0,
    val dropped: Int = 0,
)

/** A sentence the owner said, kept in memory only. */
data class Heard(val text: String, val startMs: Long, val endMs: Long)

/**
 * Microphone to text, owner voice only. Capture, VAD, speaker check and ASR each run on their own
 * thread. Every segment is broadcast to the table as SPEAKING; it is kept only if [OverlapRule] says
 * so, and its audio is zeroed as soon as it has been used. Nothing is written to disk.
 */
class ListenPipeline(
    private val capture: AudioCapture,
    private val hub: ModelHub,
    private val voice: VoiceStore,
    private val peers: PeerSpeechLog,
    private val table: TableSession,
    private val scope: CoroutineScope,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    private val _state = MutableStateFlow(ListenState())
    val state: StateFlow<ListenState> = _state.asStateFlow()

    private val _heard = MutableSharedFlow<Heard>(extraBufferCapacity = 4, onBufferOverflow = BufferOverflow.DROP_OLDEST)
    val heard: SharedFlow<Heard> = _heard.asSharedFlow()

    private val captureThread = Executors.newSingleThreadExecutor { r ->
        Thread(r, "audio-capture").apply { isDaemon = true }
    }.asCoroutineDispatcher()

    private var job: Job? = null
    private var textClear: Job? = null

    /** From a user tap or the notification action only. */
    fun start() {
        if (job?.isActive == true) return
        _state.update { it.copy(status = ListenStatus.LOADING, problem = null, detail = null) }
        job = scope.launch { run() }
    }

    fun pause() {
        job?.cancel()
        job = null
        _state.update { it.copy(status = ListenStatus.PAUSED, level = 0f, vadSpeaking = false) }
    }

    fun stop() {
        job?.cancel()
        job = null
        _state.update { it.copy(status = ListenStatus.IDLE, level = 0f, vadSpeaking = false) }
        scope.launch { hub.release() }
    }

    private class Captured(val samples: FloatArray, val startMs: Long, val endMs: Long)

    private suspend fun run() {
        try {
            if (hub.missing().isNotEmpty()) return fail(ListenProblem.MODELS_MISSING, hub.missing().joinToString())
            val owner = voice.owner() ?: return fail(ListenProblem.NOT_ENROLLED)
            val speaker = hub.speaker()
            val asr = hub.asr()
            coroutineScope {
                val segments = Channel<Captured>(SEGMENT_QUEUE, BufferOverflow.DROP_OLDEST) { it.samples.fill(0f) }
                val kept = Channel<Captured>(SEGMENT_QUEUE, BufferOverflow.DROP_OLDEST) { it.samples.fill(0f) }

                launch(hub.speakerThread) {
                    for (seg in segments) {
                        val t0 = clock()
                        val score = runCatching { Voice.cosine(speaker.embed(seg.samples), owner) }.getOrDefault(0f)
                        val matched = score >= voice.threshold.value
                        val rms = Audio.rms(seg.samples)
                        val speakerMs = clock() - t0
                        val atTable = broadcast(Speaking(seg.startMs, seg.endMs, rms, matched))
                        // Give the other phones time to report the same words before deciding.
                        if (matched && atTable) delay(PEER_WAIT_MS)
                        val decision = OverlapRule.decide(matched, seg.startMs, seg.endMs, rms, peers.recent())
                        _state.update {
                            it.copy(
                                lastScore = score,
                                lastDecision = decision,
                                lastDecisionAt = clock(),
                                segmentMs = seg.endMs - seg.startMs,
                                speakerMs = speakerMs,
                                kept = it.kept + if (decision == SegmentDecision.KEPT) 1 else 0,
                                dropped = it.dropped + if (decision == SegmentDecision.KEPT) 0 else 1,
                            )
                        }
                        if (decision == SegmentDecision.KEPT) kept.send(seg) else seg.samples.fill(0f)
                    }
                }

                launch(hub.asrThread) {
                    for (seg in kept) {
                        val t0 = clock()
                        val text = asr.transcribe(seg.samples)
                        seg.samples.fill(0f)
                        val done = clock()
                        _state.update { it.copy(asrMs = done - t0, endToTextMs = done - seg.endMs) }
                        if (text.isNotBlank()) {
                            showText(text)
                            _heard.tryEmit(Heard(text, seg.startMs, seg.endMs))
                        }
                    }
                }

                withContext(hub.vadThread) {
                    val vad = hub.newVad()
                    try {
                        val streamStart = clock()
                        var frames = 0
                        _state.update { it.copy(status = ListenStatus.LISTENING) }
                        capture.frames().flowOn(captureThread).collect { frame ->
                            if (++frames % LEVEL_EVERY_FRAMES == 0) {
                                val level = Audio.rms(frame)
                                _state.update { it.copy(level = level, vadSpeaking = vad.speaking) }
                            }
                            for (s in vad.accept(frame)) {
                                val start = streamStart + Audio.millis(s.startSample)
                                segments.send(Captured(s.samples, start, start + Audio.millis(s.samples.size.toLong())))
                            }
                            frame.fill(0f)
                        }
                    } finally {
                        vad.close()
                        segments.close()
                        kept.close()
                    }
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: SecurityException) {
            fail(ListenProblem.MIC_DENIED, e.message)
        } catch (e: Exception) {
            fail(ListenProblem.FAILED, e.message ?: e.javaClass.simpleName)
        }
    }

    /** Sends SPEAKING to every linked phone. Returns whether this phone is at a table. */
    private suspend fun broadcast(message: Speaking): Boolean = withContext(Dispatchers.Main) {
        val phase = table.state.value.phase
        val atTable = phase == Phase.HOSTING || phase == Phase.JOINED
        if (atTable) table.router.broadcast(message)
        atTable
    }

    private fun showText(text: String) {
        _state.update { it.copy(lastText = text) }
        textClear?.cancel()
        textClear = scope.launch {
            delay(TEXT_TTL_MS)
            _state.update { it.copy(lastText = null) }
        }
    }

    private fun fail(problem: ListenProblem, detail: String? = null) {
        _state.update { it.copy(status = ListenStatus.IDLE, problem = problem, detail = detail, level = 0f) }
    }

    companion object {
        const val TEXT_TTL_MS = 30_000L
        const val PEER_WAIT_MS = 500L
        private const val SEGMENT_QUEUE = 4
        private const val LEVEL_EVERY_FRAMES = 3
    }
}
