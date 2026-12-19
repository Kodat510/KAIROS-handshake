package com.kairos.handshake.listen

/** A SPEAKING event from another phone, already moved to this phone's clock. */
data class PeerSpeech(
    val memberId: String,
    val startMs: Long,
    val endMs: Long,
    val rms: Float,
    val ownerMatched: Boolean,
)

enum class SegmentDecision { KEPT, NOT_OWNER, PEER_OWNER_LOUDER }

/**
 * A phone keeps a segment only if its owner's voice matches AND no other phone reported an overlapping
 * SPEAKING event with ownerMatched = true and a higher rms (that phone's owner said it).
 */
object OverlapRule {
    fun decide(ownerMatched: Boolean, startMs: Long, endMs: Long, rms: Float, peers: List<PeerSpeech>): SegmentDecision =
        when {
            !ownerMatched -> SegmentDecision.NOT_OWNER
            peers.any { it.ownerMatched && it.rms > rms && it.startMs < endMs && startMs < it.endMs } ->
                SegmentDecision.PEER_OWNER_LOUDER
            else -> SegmentDecision.KEPT
        }

    /**
     * Moves a peer's times to this phone's clock. The offset comes from the message's send time `ts`
     * against its arrival time; Nearby latency (tens of ms) is small next to segments of 0.5 to 8 s.
     */
    fun toLocal(startMs: Long, endMs: Long, sentAt: Long, receivedAt: Long): Pair<Long, Long> {
        val offset = receivedAt - sentAt
        return (startMs + offset) to (endMs + offset)
    }
}
