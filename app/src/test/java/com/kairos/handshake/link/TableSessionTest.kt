package com.kairos.handshake.link

import com.kairos.handshake.identity.LocalIdentity
import com.kairos.handshake.pair.TableInvite
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TableSessionTest {
    private val net = FakeNearby()

    private inner class Phone(name: String, retries: Boolean = false) {
        val signer = TestSigner()
        val identity: LocalIdentity = testIdentity(name, signer)
        val node = net.node(name)
        // With retries on, short delays (retries) run; the auth timeout never fires.
        val session = TableSession(node, signer, { identity }, schedule = { delay, action ->
            if (retries && delay < TableSession.AUTH_TIMEOUT_MS) net.later(action)
        })
            .also { node.events = it }
        val state get() = session.state.value
    }

    private fun tableOf(vararg names: String): List<Phone> {
        val phones = names.map { Phone(it) }
        val invite = phones.first().session.startTable()
        phones.drop(1).forEach { it.session.join(invite) }
        net.run()
        return phones
    }

    @Test fun threePhonesFormAFullMeshWithOneRoster() {
        val (a, b, c) = tableOf("Arun", "Priya", "Chitra")
        assertEquals(Phase.HOSTING, a.state.phase)
        assertEquals(Phase.JOINED, b.state.phase)
        assertEquals(Phase.JOINED, c.state.phase)
        listOf(a, b, c).forEach { phone ->
            assertEquals(setOf(a, b, c).map { it.identity.id }.toSet(), phone.state.roster.map { it.id }.toSet())
            assertEquals(3 - 1, phone.state.linked.size)
        }
    }

    @Test fun messageFromAToBNeverReachesC() {
        val (a, b, c) = tableOf("Arun", "Priya", "Chitra")
        net.deliveries.clear()

        assertTrue(a.session.sendTest(b.identity.id))
        assertTrue(b.session.sendTest(c.identity.id))
        net.run()

        assertEquals(
            listOf(FakeNearby.Delivery("Arun", "Priya", "SEALED"), FakeNearby.Delivery("Priya", "Chitra", "SEALED")),
            net.deliveries,
        )
        assertTrue(c.state.log.none { it.text == "RX TEST from Arun" })
        assertTrue(b.state.log.any { it.text == "RX TEST from Arun" })
    }

    @Test fun speakingPingReachesEveryOtherPhone() {
        val (a, b, c) = tableOf("Arun", "Priya", "Chitra")
        net.deliveries.clear()
        assertEquals(2, b.session.pingSpeaking())
        net.run()
        assertEquals(setOf("Arun", "Chitra"), net.deliveries.map { it.to }.toSet())
        assertTrue(net.deliveries.all { it.type == "SPEAKING" && it.from == "Priya" })
        assertTrue(listOf(a, c).all { p -> p.state.log.any { it.text == "RX SPEAKING from Priya" } })
    }

    @Test fun joinerRetriesWhenTheFirstConnectionFails() {
        val host = Phone("Arun", retries = true)
        val joiner = Phone("Priya", retries = true)
        val invite = host.session.startTable()
        net.failNextRequestTo += "Arun"
        joiner.session.join(invite)
        net.run()
        assertTrue(joiner.state.log.any { it.text == "Could not reach the host, retrying" })
        assertEquals(Phase.JOINED, joiner.state.phase)
        assertEquals(setOf(host.identity.id), joiner.state.linked)
    }

    @Test fun joinerWithWrongSecretGetsNoRoster() {
        val host = Phone("Arun")
        val intruder = Phone("Mallory")
        val invite = host.session.startTable()
        intruder.session.join(invite.copy(sessionSecret = TableInvite.create("x", host.signer.publicKeyB64).sessionSecret))
        net.run()
        assertEquals(Phase.JOINING, intruder.state.phase)
        assertEquals(listOf(host.identity.id), host.state.roster.map { it.id })
        assertTrue(net.deliveries.none { it.type == "ROSTER" || it.type == "WELCOME" })
    }

    @Test fun joinerRejectsAHostThatIsNotInTheQr() {
        val host = Phone("Arun")
        val joiner = Phone("Priya")
        val invite = host.session.startTable()
        joiner.session.join(invite.copy(hostPub = TestSigner().publicKeyB64))
        net.run()
        assertEquals(Phase.JOINING, joiner.state.phase)
        assertTrue(joiner.state.linked.isEmpty())
    }

    @Test fun tableIsCappedAtFivePhones() {
        val phones = tableOf("P1", "P2", "P3", "P4", "P5", "P6")
        assertEquals(TableSession.MAX_MEMBERS, phones.first().state.roster.size)
        assertEquals(Phase.JOINING, phones.last().state.phase)
        phones.take(5).forEach { assertEquals(4, it.state.linked.size) }
    }
}
