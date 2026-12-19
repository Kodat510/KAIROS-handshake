package com.kairos.handshake.listen

import org.junit.Assert.assertEquals
import org.junit.Test

class OverlapRuleTest {
    private fun peer(start: Long, end: Long, rms: Float, owner: Boolean) = PeerSpeech("p", start, end, rms, owner)

    @Test fun keepsOwnSpeechWithNoPeers() {
        assertEquals(SegmentDecision.KEPT, OverlapRule.decide(true, 1000, 3000, 0.2f, emptyList()))
    }

    @Test fun dropsWhenOwnerDoesNotMatch() {
        assertEquals(SegmentDecision.NOT_OWNER, OverlapRule.decide(false, 1000, 3000, 0.9f, emptyList()))
    }

    @Test fun dropsWhenALouderPeerOwnerOverlaps() {
        val peers = listOf(peer(2500, 4000, 0.3f, owner = true))
        assertEquals(SegmentDecision.PEER_OWNER_LOUDER, OverlapRule.decide(true, 1000, 3000, 0.2f, peers))
    }

    @Test fun keepsWhenOverlappingPeerIsQuieter() {
        val peers = listOf(peer(1500, 2500, 0.1f, owner = true))
        assertEquals(SegmentDecision.KEPT, OverlapRule.decide(true, 1000, 3000, 0.2f, peers))
    }

    @Test fun keepsWhenLouderPeerIsNotItsOwner() {
        val peers = listOf(peer(1500, 2500, 0.5f, owner = false))
        assertEquals(SegmentDecision.KEPT, OverlapRule.decide(true, 1000, 3000, 0.2f, peers))
    }

    @Test fun keepsWhenLouderPeerOwnerDoesNotOverlap() {
        val peers = listOf(peer(3000, 4000, 0.5f, owner = true), peer(0, 1000, 0.5f, owner = true))
        assertEquals(SegmentDecision.KEPT, OverlapRule.decide(true, 1000, 3000, 0.2f, peers))
    }

    @Test fun peerTimesMoveByTheClockOffset() {
        // Peer clock is 5 s behind: it sent at 10_000 its time, we got it at 15_050 ours.
        assertEquals(14_050L to 14_850L, OverlapRule.toLocal(9_000, 9_800, sentAt = 10_000, receivedAt = 15_050))
    }
}
