package com.kairos.handshake.extract

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Runs every heard sentence through the [Extractor], one at a time, and keeps the latest result in
 * memory for [TTL_MS] (it holds the sentence). A result with deal fields goes to [onDeal] with the time
 * the sentence started, which the receiver rule needs.
 */
class ExtractionFeed(
    private val extractor: Extractor,
    sentences: Flow<Pair<String, Long>>,
    private val rosterNames: () -> List<String>,
    private val lang: () -> Lang = { Lang.ENGLISH },
    private val scope: CoroutineScope,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    var onDeal: ((Extraction, Long) -> Unit)? = null

    private val _last = MutableStateFlow<Extraction?>(null)
    val last: StateFlow<Extraction?> = _last.asStateFlow()

    private val _busy = MutableStateFlow(false)
    val busy: StateFlow<Boolean> = _busy.asStateFlow()

    private val lock = Mutex()
    private var clear: Job? = null

    init {
        scope.launch { sentences.collect { (text, startMs) -> submit(text, startMs) } }
    }

    /** [startMs] defaults to now for a typed test sentence. */
    suspend fun submit(sentence: String, startMs: Long = clock()): Extraction = lock.withLock {
        _busy.value = true
        val result = try {
            extractor.extract(sentence, rosterNames(), lang()).also(::publish)
        } finally {
            _busy.value = false
        }
        if (result.fields != null) onDeal?.invoke(result, startMs)
        result
    }

    private fun publish(result: Extraction) {
        _last.value = result
        clear?.cancel()
        clear = scope.launch {
            delay(TTL_MS)
            _last.value = null
        }
    }

    companion object {
        const val TTL_MS = 30_000L
    }
}
