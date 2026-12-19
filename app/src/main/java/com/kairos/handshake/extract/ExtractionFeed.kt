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
 * memory for [TTL_MS] (it holds the sentence). M4 turns results with fields into deal drafts.
 */
class ExtractionFeed(
    private val extractor: Extractor,
    sentences: Flow<String>,
    private val rosterNames: () -> List<String>,
    private val scope: CoroutineScope,
) {
    private val _last = MutableStateFlow<Extraction?>(null)
    val last: StateFlow<Extraction?> = _last.asStateFlow()

    private val _busy = MutableStateFlow(false)
    val busy: StateFlow<Boolean> = _busy.asStateFlow()

    private val lock = Mutex()
    private var clear: Job? = null

    init {
        scope.launch { sentences.collect { submit(it) } }
    }

    suspend fun submit(sentence: String): Extraction = lock.withLock {
        _busy.value = true
        try {
            extractor.extract(sentence, rosterNames()).also(::publish)
        } finally {
            _busy.value = false
        }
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
