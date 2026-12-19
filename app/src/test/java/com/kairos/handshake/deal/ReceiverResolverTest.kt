package com.kairos.handshake.deal

import com.kairos.handshake.listen.PeerSpeech
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ReceiverResolverTest {
    private val priya = Member("p", "Priya")
    private val chitra = Member("c", "Chitra")
    private val others = listOf(priya, chitra)
    private fun spoke(id: String, end: Long, owner: Boolean = true) = PeerSpeech(id, end - 1000, end, 0.1f, owner)

    @Test fun nameSaidWins() {
        val r = ReceiverResolver.resolve("Priya, I'll bring it tomorrow", 50_000, others, listOf(spoke("c", 49_000)))
        assertEquals(priya, r)
    }

    @Test fun lastOwnerMatchedSpeakerWithinTwentySeconds() {
        val events = listOf(spoke("p", 40_000), spoke("c", 45_000), spoke("p", 48_000, owner = false))
        assertEquals(chitra, ReceiverResolver.resolve("I'll bring it", 50_000, others, events))
    }

    @Test fun tooOldOrLaterSpeechDoesNotCount() {
        assertNull(ReceiverResolver.resolve("I'll bring it", 50_000, others, listOf(spoke("p", 29_000), spoke("c", 51_000))))
    }

    @Test fun twoNamesSaidAsksToWhom() {
        assertNull(ReceiverResolver.resolve("Priya and Chitra, I'll bring it", 50_000, others, emptyList()))
    }

    @Test fun nameInsideAnotherWordDoesNotCount() {
        assertNull(ReceiverResolver.resolve("I'll bring the priyanka file", 50_000, others, emptyList()))
    }
}
