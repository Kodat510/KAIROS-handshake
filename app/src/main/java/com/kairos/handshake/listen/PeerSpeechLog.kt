package com.kairos.handshake.listen

/** Recent SPEAKING events from other phones, in this phone's clock. Kept for [KEEP_MS]. Thread safe. */
class PeerSpeechLog(private val clock: () -> Long = System::currentTimeMillis) {
    private val events = ArrayDeque<PeerSpeech>()

    @Synchronized
    fun add(event: PeerSpeech) {
        prune()
        events.addLast(event)
    }

    @Synchronized
    fun recent(): List<PeerSpeech> {
        prune()
        return events.toList()
    }

    private fun prune() {
        val cutoff = clock() - KEEP_MS
        while (events.isNotEmpty() && events.first().endMs < cutoff) events.removeFirst()
    }

    companion object {
        const val KEEP_MS = 30_000L
    }
}
