package com.kairos.handshake.deal

import com.kairos.handshake.data.Deal
import com.kairos.handshake.data.DealStatus
import com.kairos.handshake.identity.Crypto
import com.kairos.handshake.link.DirectMessage
import com.kairos.handshake.link.Draft
import com.kairos.handshake.link.Tap
import com.kairos.handshake.link.TestSigner
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Three phones; deals between two of them. Messages are delivered at once, in order. */
class DealEngineTest {
    private inner class Phone(val id: String) : DealPort {
        val signer = TestSigner()
        val db = mutableMapOf<String, Deal>()
        val events = mutableListOf<DealEvent>()
        val received = mutableListOf<DirectMessage>()
        lateinit var engine: DealEngine

        override val myId get() = id
        override fun send(memberId: String, message: DirectMessage): Boolean {
            val to = phones[memberId] ?: return false
            to.received += message
            to.engine.onMessage(id, message)
            return true
        }
        override fun sign(data: ByteArray) = signer.sign(data)
        override fun publicKeyOf(memberId: String) = phones[memberId]?.signer?.publicKeyB64
        override suspend fun load(dealId: String) = db[dealId]
        override suspend fun save(deal: Deal) { db[deal.id] = deal }
        override suspend fun openDealsWith(memberId: String) =
            db.values.filter { it.status == DealStatus.SIGNED && (it.ownerId == memberId || it.receiverId == memberId) }
        override fun event(event: DealEvent) { events += event }
    }

    private val phones = mutableMapOf<String, Phone>()
    private val arun = phone("a".repeat(32))
    private val priya = phone("b".repeat(32))
    private val chitra = phone("c".repeat(32))

    private fun phone(id: String) = Phone(id).also {
        it.engine = DealEngine(it, CoroutineScope(Dispatchers.Unconfined), clock = { 1_000L })
        phones[id] = it
    }

    private fun propose(receiver: String? = priya.id) = arun.engine.propose(
        "the motor driver", "2026-12-21T09:00+05:30", true, "I'll bring the motor driver tomorrow", arun.id, receiver,
    )

    private fun dealId() = arun.engine.cards.value.single().deal.id

    @Test fun bothYesSavesTheSameSignedDealOnBothPhonesAndNothingReachesTheThird() {
        propose()
        val id = dealId()
        assertEquals(CardStatus.OPEN, priya.engine.cards.value.single().status)
        arun.engine.yes(id)
        assertTrue(arun.db.isEmpty())
        priya.engine.yes(id)

        val a = arun.db.getValue(id)
        val p = priya.db.getValue(id)
        assertEquals(a, p)
        assertEquals(DealStatus.SIGNED, a.status)
        assertTrue(Crypto.verify(arun.signer.publicKeyB64, Canonical.bytes(a.wire()), a.ownerSig))
        assertTrue(Crypto.verify(priya.signer.publicKeyB64, Canonical.bytes(a.wire()), a.receiverSig))
        assertEquals(CardStatus.SIGNED, arun.engine.cards.value.single().status)
        assertTrue(chitra.received.isEmpty())
        assertTrue(chitra.engine.cards.value.isEmpty())
    }

    @Test fun oneYesAloneSavesNothing() {
        propose()
        priya.engine.yes(dealId())
        assertTrue(arun.db.isEmpty() && priya.db.isEmpty())
    }

    @Test fun fixClearsEarlierYesSoTheOldSignatureDoesNotCount() {
        propose()
        val id = dealId()
        priya.engine.yes(id)
        arun.engine.fix(id, "the motor driver and cables", null, false)
        assertEquals("the motor driver and cables", priya.engine.cards.value.single().deal.item)
        arun.engine.yes(id)
        assertTrue(arun.db.isEmpty())
        priya.engine.yes(id)
        assertEquals("the motor driver and cables", arun.db.getValue(id).item)
        assertNull(arun.db.getValue(id).dueIso)
    }

    @Test fun photoHashIsSignedByBothAndLabelsReachOnlyThePeer() {
        propose()
        val id = dealId()
        priya.engine.yes(id)
        val sha = "e".repeat(64)
        arun.engine.attachPhoto(id, sha, listOf("Electronics", "Circuit|board", "Electronics", "Cable", "Gadget"))
        val seen = priya.engine.cards.value.single()
        assertEquals(sha, seen.deal.photoSha256)
        assertEquals(listOf("Electronics", "Circuit board", "Cable"), seen.photoLabels)
        assertNull("the photo clears Priya's earlier Yes", seen.mySig)
        arun.engine.yes(id)
        priya.engine.yes(id)
        val saved = arun.db.getValue(id)
        assertEquals(sha, saved.photoSha256)
        assertEquals("Electronics|Circuit board|Cable", priya.db.getValue(id).photoLabels)
        assertTrue(Crypto.verify(priya.signer.publicKeyB64, Canonical.bytes(saved.wire()), saved.receiverSig))
        assertTrue(chitra.received.isEmpty())
    }

    @Test fun photoOnToWhomCardTravelsWithTheDraft() {
        propose(receiver = null)
        val id = dealId()
        arun.engine.attachPhoto(id, "f".repeat(64), listOf("Tool"))
        assertTrue(priya.received.isEmpty())
        arun.engine.chooseReceiver(id, priya.id)
        val seen = priya.engine.cards.value.single()
        assertEquals("f".repeat(64), seen.deal.photoSha256)
        assertEquals(listOf("Tool"), seen.photoLabels)
    }

    @Test fun badPhotoHashFromPeerIsIgnored() {
        propose()
        val id = dealId()
        arun.engine.onMessage(
            priya.id,
            com.kairos.handshake.link.Fix(id, mapOf(DealEngine.FIELD_ITEM to "x", DealEngine.FIELD_PHOTO to "not-a-hash")),
        )
        assertEquals("the motor driver", arun.engine.cards.value.single().deal.item)
        assertNull(arun.engine.cards.value.single().deal.photoSha256)
    }

    @Test fun forgedSignatureIsIgnored() {
        propose()
        val id = dealId()
        arun.engine.yes(id)
        arun.engine.onMessage(priya.id, Tap(id, DealEngine.YES, chitra.signer.sign(Canonical.bytes(arun.engine.cards.value.single().deal))))
        assertTrue(arun.db.isEmpty())
    }

    @Test fun noDeclinesOnBothPhones() {
        propose()
        val id = dealId()
        priya.engine.no(id)
        assertEquals(CardStatus.DECLINED, arun.engine.cards.value.single().status)
        arun.engine.yes(id)
        assertTrue(arun.db.isEmpty())
    }

    @Test fun unknownReceiverAsksToWhomAndSendsNothingUntilPicked() {
        propose(receiver = null)
        val id = dealId()
        assertEquals(CardStatus.NEEDS_RECEIVER, arun.engine.cards.value.single().status)
        assertTrue(priya.received.isEmpty() && chitra.received.isEmpty())
        arun.engine.chooseReceiver(id, priya.id)
        assertEquals(1, priya.received.size)
        assertTrue(chitra.received.isEmpty())
    }

    @Test fun draftNotAddressedToThisPhoneIsDropped() {
        val wire = com.kairos.handshake.link.DealWire("d".repeat(32), arun.id, priya.id, "x", null, 1, "I'll bring x")
        chitra.engine.onMessage(arun.id, Draft(wire))
        assertTrue(chitra.engine.cards.value.isEmpty())
    }

    @Test fun receiverMarksDoneAndOwnerVerifiesIt() {
        propose()
        val id = dealId()
        arun.engine.yes(id)
        priya.engine.yes(id)
        arun.engine.markDone(id)
        assertEquals(DealStatus.SIGNED, arun.db.getValue(id).status)
        priya.engine.markDone(id)
        assertEquals(DealStatus.DONE, priya.db.getValue(id).status)
        assertEquals(DealStatus.DONE, arun.db.getValue(id).status)
        assertNotNull(arun.db.getValue(id).doneSig)
        assertTrue(chitra.received.isEmpty())
    }

    @Test fun doneMadeWhileApartArrivesOnReconnect() {
        propose()
        val id = dealId()
        arun.engine.yes(id)
        priya.engine.yes(id)
        val gone = phones.remove(arun.id)!!
        priya.engine.markDone(id)
        assertEquals(DealStatus.SIGNED, gone.db.getValue(id).status)
        phones[arun.id] = gone
        arun.engine.onLinked(priya.id)
        assertEquals(DealStatus.DONE, arun.db.getValue(id).status)
    }

    @Test fun meetAgainOnlyForDealsOpenOnBothPhonesAndOnlyBetweenTheTwo() {
        propose()
        val id = dealId()
        arun.engine.yes(id)
        priya.engine.yes(id)
        arun.engine.onLinked(priya.id)
        val seen = priya.events.filterIsInstance<DealEvent.MeetAgain>().single()
        assertEquals(arun.id, seen.peerId)
        assertEquals(listOf(id), seen.deals.map { it.id })
        assertTrue(chitra.received.isEmpty())
        priya.engine.markDone(id)
        priya.events.clear()
        arun.engine.onLinked(priya.id)
        assertTrue(priya.events.none { it is DealEvent.MeetAgain })
    }
}
