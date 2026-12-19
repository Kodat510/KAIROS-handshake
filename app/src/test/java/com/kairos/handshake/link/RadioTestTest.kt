package com.kairos.handshake.link

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RadioTestTest {
    private val net = FakeNearby()

    private inner class Phone(id: String) {
        val node = net.node(id)
        // Only the first ping runs: repeating pings would never let the event loop settle.
        private var pings = 0
        val test = RadioTest(node, shortId = { id }, schedule = { _, action -> if (pings++ < 1) net.later(action) })
            .also { node.events = it }
        val state get() = test.state.value
    }

    @Test fun twoPhonesConnectAndPingWithoutATable() {
        val a = Phone("aaaa")
        val b = Phone("bbbb")
        a.test.start()
        b.test.start()
        net.run()

        assertTrue(a.state.connected)
        assertTrue(b.state.connected)
        assertEquals("bbbb", a.state.peer)
        assertTrue(a.state.pings >= 1)
        // Only test pings and echoes travel, point to point.
        assertTrue(net.deliveries.all { it.type == "TEST" })
    }

    @Test fun tableEndpointsAreIgnored() {
        val a = Phone("aaaa")
        val other = net.node("table").also { it.events = a.test }
        other.startAdvertising("abcd.H")
        a.test.start()
        net.run()

        assertFalse(a.state.connected)
        assertEquals(null, a.state.peer)
    }

    @Test fun stopDisconnects() {
        val a = Phone("aaaa")
        val b = Phone("bbbb")
        a.test.start()
        b.test.start()
        net.run()
        a.test.stop()
        net.run()

        assertFalse(a.state.running)
        assertFalse(b.state.connected)
    }
}
