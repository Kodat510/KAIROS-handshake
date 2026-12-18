package com.kairos.handshake.link

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class RouterTest {
    private data class Sent(val endpointId: String, val type: String)

    private val sent = mutableListOf<Sent>()
    private val router = Router { endpoint, bytes ->
        sent += Sent(endpoint, TableSession.typeOf(MessageCodec.decode(bytes)!!))
    }

    private val deal = DealWire("d1", "idA", "idB", "motor driver", null, 1L, "I'll bring the motor driver")

    @Before fun linkThreeMembers() {
        router.bind("B", "ep-b")
        router.bind("C", "ep-c")
        router.bind("H", "ep-h")
    }

    @Test fun dealMessagesReachExactlyOneEndpoint() {
        assertTrue(router.sendTo("B", Draft(deal)))
        assertTrue(router.sendTo("B", Tap("d1", "yes", "sig")))
        assertTrue(router.sendTo("B", Done("d1", "sig")))

        assertEquals(listOf(Sent("ep-b", "DRAFT"), Sent("ep-b", "TAP"), Sent("ep-b", "DONE")), sent)
        assertTrue(sent.none { it.endpointId == "ep-c" || it.endpointId == "ep-h" })
    }

    @Test fun dealMessagesNeverTakeTheBroadcastPath() {
        listOf(Draft(deal), Tap("d1", "yes", "sig"), Done("d1", "sig")).forEach { message ->
            // The type system already forbids router.broadcast(message); the generic entry point refuses too.
            assertFalse(message is BroadcastMessage)
            val result = runCatching { router.route(message, toMemberId = null) }
            assertTrue(result.isFailure)
        }
        assertTrue(sent.isEmpty())
    }

    @Test fun directMessageToUnlinkedMemberIsNotSentAnywhere() {
        assertFalse(router.sendTo("D", Draft(deal)))
        assertTrue(sent.isEmpty())
    }

    @Test fun broadcastGoesToEveryLinkedMember() {
        assertEquals(3, router.broadcast(Speaking(0, 10, 0.5f, ownerMatched = true)))
        assertEquals(setOf("ep-b", "ep-c", "ep-h"), sent.map { it.endpointId }.toSet())
        assertTrue(sent.all { it.type == "SPEAKING" })
    }

    @Test fun broadcastTypesRefuseATarget() {
        assertTrue(runCatching { router.route(Speaking(0, 10, 0.5f, true), toMemberId = "B") }.isFailure)
        assertTrue(sent.isEmpty())
    }

    @Test fun unbindStopsDelivery() {
        router.unbindEndpoint("ep-b")
        assertFalse(router.sendTo("B", Draft(deal)))
        assertEquals(2, router.broadcast(Speaking(0, 10, 0.5f, true)))
    }
}
