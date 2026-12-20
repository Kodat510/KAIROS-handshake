package com.kairos.handshake.deal

import com.kairos.handshake.data.Deal
import com.kairos.handshake.data.DealStatus
import com.kairos.handshake.identity.Crypto
import com.kairos.handshake.link.Ack
import com.kairos.handshake.link.DealWire
import com.kairos.handshake.link.DirectMessage
import com.kairos.handshake.link.Done
import com.kairos.handshake.link.Draft
import com.kairos.handshake.link.Fix
import com.kairos.handshake.link.Ping
import com.kairos.handshake.link.Tap
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class CardStatus {
    /** Made on this phone; nobody said who it is for. Shows "To whom?" and sends nothing. */
    NEEDS_RECEIVER,

    /** On both phones, waiting for both Yes taps. */
    OPEN,

    /** Both signatures verified and saved. */
    SIGNED,

    /** One side tapped No, or dismissed it. */
    DECLINED,

    /** Could not reach the other phone. */
    NOT_SENT,
}

/** A deal card on screen. [deal] is what both phones would sign; [mySig] and [peerSig] are over its current bytes. */
data class Card(
    val deal: DealWire,
    val peerId: String?,
    val status: CardStatus,
    val mySig: String? = null,
    val peerSig: String? = null,
    val clockTime: Boolean = false,
    /** Labels of the attached photo, shown as chips. Not signed: the photo's SHA-256 is. */
    val photoLabels: List<String> = emptyList(),
) {
    val iAmOwner: Boolean get() = peerId == null || deal.receiverId == peerId
}

sealed interface DealEvent {
    data class Arrived(val card: Card, val fromPeer: Boolean) : DealEvent
    data class Signed(val deal: Deal) : DealEvent
    data class Finished(val deal: Deal) : DealEvent

    /** The other person's phone linked and we both still have these deals open. */
    data class MeetAgain(val peerId: String, val deals: List<Deal>) : DealEvent
}

/** What the engine needs from the rest of the app. */
interface DealPort {
    val myId: String

    /** Sends one sealed message to one member; false if there is no link to them. */
    fun send(memberId: String, message: DirectMessage): Boolean

    fun sign(data: ByteArray): String

    fun publicKeyOf(memberId: String): String?

    suspend fun load(dealId: String): Deal?

    suspend fun save(deal: Deal)

    suspend fun openDealsWith(memberId: String): List<Deal>

    fun event(event: DealEvent)
}

/**
 * The deal protocol between exactly two phones (CLAUDE.md section 7):
 * DRAFT, then FIX from either side (which clears both Yes signatures), then TAP yes with a signature over
 * the canonical bytes from both. A phone saves the deal only when it holds its own signature and a peer
 * signature that verifies against the peer's roster key; then it sends ACK. DONE is the receiver's
 * signature over the canonical bytes plus "DONE". PING on reconnect resends Done for deals the peer
 * still has open.
 *
 * Messages go through [DealPort.send], which seals them for the one other member. Call it from one thread.
 */
class DealEngine(
    private val port: DealPort,
    private val scope: CoroutineScope,
    private val clock: () -> Long = System::currentTimeMillis,
    private val newId: () -> String = { Crypto.hex(Crypto.randomBytes(ID_BYTES)) },
) {
    private val _cards = MutableStateFlow<List<Card>>(emptyList())
    val cards: StateFlow<List<Card>> = _cards.asStateFlow()

    /**
     * A promise heard on this phone. [ownerId] does the thing, [receiverId] gets it; one of them is this
     * phone's owner. A null other party makes a "To whom?" card.
     */
    fun propose(item: String, dueIso: String?, clockTime: Boolean, sentence: String, ownerId: String?, receiverId: String?) {
        val me = port.myId
        val deal = DealWire(
            id = newId(),
            ownerId = ownerId ?: me,
            receiverId = receiverId ?: "",
            item = item.take(MAX_ITEM),
            dueIso = dueIso,
            createdAt = clock(),
            sourceText = sentence.take(MAX_SOURCE),
        )
        val peer = listOf(deal.ownerId, deal.receiverId).firstOrNull { it.isNotEmpty() && it != me }
        val card = Card(deal, peer, if (peer == null) CardStatus.NEEDS_RECEIVER else CardStatus.OPEN, clockTime = clockTime)
        put(card)
        if (peer != null) sendDraft(card) else port.event(DealEvent.Arrived(card, fromPeer = false))
    }

    /** "To whom?": this phone's owner promised [memberId]. */
    fun chooseReceiver(dealId: String, memberId: String) {
        val card = find(dealId) ?: return
        if (card.status != CardStatus.NEEDS_RECEIVER) return
        val updated = card.copy(deal = card.deal.copy(ownerId = port.myId, receiverId = memberId), peerId = memberId, status = CardStatus.OPEN)
        put(updated)
        sendDraft(updated)
    }

    /** Edits the item or the due time on both phones. Any Yes given so far no longer counts. */
    fun fix(dealId: String, item: String, dueIso: String?, clockTime: Boolean) {
        val card = find(dealId) ?: return
        if (card.status == CardStatus.SIGNED) return
        val deal = card.deal.copy(item = item.take(MAX_ITEM).trim(), dueIso = dueIso)
        val updated = card.copy(deal = deal, mySig = null, peerSig = null, clockTime = clockTime)
        put(updated)
        sendFix(updated)
    }

    /**
     * Attaches a photo (its SHA-256 and labels) to a card before signing, or removes it with a null
     * [sha256]. The hash is part of the canonical bytes, so like a Fix it clears any Yes given so far.
     * The photo itself stays on this phone.
     */
    fun attachPhoto(dealId: String, sha256: String?, labels: List<String>) {
        val card = find(dealId) ?: return
        if (card.status != CardStatus.OPEN && card.status != CardStatus.NEEDS_RECEIVER) return
        if (sha256 != null && !SHA256.matches(sha256)) return
        val updated = card.copy(
            deal = card.deal.copy(photoSha256 = sha256),
            photoLabels = if (sha256 == null) emptyList() else cleanLabels(labels),
            mySig = null,
            peerSig = null,
        )
        put(updated)
        sendFix(updated)
    }

    private fun sendFix(card: Card) {
        val peer = card.peerId ?: return
        if (card.status != CardStatus.OPEN) return
        val d = card.deal
        port.send(
            peer,
            Fix(
                d.id,
                mapOf(
                    FIELD_ITEM to d.item,
                    FIELD_DUE to (d.dueIso ?: ""),
                    FIELD_CLOCK to card.clockTime.toString(),
                    FIELD_PHOTO to (d.photoSha256 ?: ""),
                    FIELD_LABELS to card.photoLabels.joinToString(LABEL_SEPARATOR),
                ),
            ),
        )
    }

    fun yes(dealId: String) {
        val card = find(dealId) ?: return
        val peer = card.peerId ?: return
        if (card.status != CardStatus.OPEN) return
        val sig = port.sign(Canonical.bytes(card.deal))
        val signed = card.copy(mySig = sig)
        put(signed)
        port.send(peer, Tap(dealId, YES, sig))
        maybeSave(signed)
    }

    fun no(dealId: String) {
        val card = find(dealId) ?: return
        card.peerId?.let { if (card.status == CardStatus.OPEN) port.send(it, Tap(dealId, NO)) }
        put(card.copy(status = CardStatus.DECLINED, mySig = null))
    }

    /** Removes a card from the screen (a signed one stays in the database). */
    fun dismiss(dealId: String) = _cards.update { list -> list.filterNot { it.deal.id == dealId } }

    /** The receiver marks a signed deal done: signs the canonical bytes plus "DONE" and tells the owner. */
    fun markDone(dealId: String) {
        scope.launch {
            val deal = port.load(dealId) ?: return@launch
            if (deal.receiverId != port.myId || deal.status != DealStatus.SIGNED) return@launch
            val sig = port.sign(Canonical.doneBytes(deal.wire()))
            val done = deal.copy(status = DealStatus.DONE, doneSig = sig, doneAt = clock())
            port.save(done)
            port.event(DealEvent.Finished(done))
            port.send(deal.ownerId, Done(dealId, sig))
        }
    }

    /** On (re)connecting to [memberId]: tell them which of our deals are still open. */
    fun onLinked(memberId: String) {
        scope.launch {
            val open = port.openDealsWith(memberId).filter { it.status == DealStatus.SIGNED }.map { it.id }
            port.send(memberId, Ping(open))
        }
    }

    fun onMessage(from: String, message: DirectMessage) {
        when (message) {
            is Draft -> onDraft(from, message)
            is Fix -> onFix(from, message)
            is Tap -> onTap(from, message)
            is Done -> onDone(from, message)
            is Ping -> onPing(from, message)
            is Ack -> Unit
            else -> Unit
        }
    }

    private fun onDraft(from: String, draft: Draft) {
        val deal = draft.deal
        val me = port.myId
        val parties = setOf(deal.ownerId, deal.receiverId)
        val valid = parties == setOf(from, me) && from != me && deal.item.isNotBlank() &&
            deal.item.length <= MAX_ITEM && deal.sourceText.length <= MAX_SOURCE && ID.matches(deal.id) &&
            (deal.photoSha256 == null || SHA256.matches(deal.photoSha256)) && find(deal.id) == null
        if (!valid) return
        val labels = if (deal.photoSha256 == null) emptyList() else cleanLabels(draft.photoLabels)
        val card = Card(deal, from, CardStatus.OPEN, clockTime = draft.clockTime && deal.dueIso != null, photoLabels = labels)
        put(card)
        port.event(DealEvent.Arrived(card, fromPeer = true))
    }

    private fun onFix(from: String, fix: Fix) {
        val card = find(fix.dealId) ?: return
        if (card.peerId != from || card.status != CardStatus.OPEN) return
        val item = fix.fields[FIELD_ITEM]?.take(MAX_ITEM)?.takeIf { it.isNotBlank() } ?: card.deal.item
        val due = fix.fields[FIELD_DUE]?.ifEmpty { null }
        val photo = fix.fields[FIELD_PHOTO]?.ifEmpty { null }
        if (photo != null && !SHA256.matches(photo)) return
        val labels = if (photo == null) emptyList() else cleanLabels(fix.fields[FIELD_LABELS].orEmpty().split(LABEL_SEPARATOR))
        put(
            card.copy(
                deal = card.deal.copy(item = item, dueIso = due, photoSha256 = photo),
                mySig = null,
                peerSig = null,
                clockTime = fix.fields[FIELD_CLOCK] == "true",
                photoLabels = labels,
            ),
        )
    }

    private fun onTap(from: String, tap: Tap) {
        val card = find(tap.dealId) ?: return
        if (card.peerId != from || card.status != CardStatus.OPEN) return
        if (tap.choice == NO) {
            put(card.copy(status = CardStatus.DECLINED))
            return
        }
        val sig = tap.sig ?: return
        val pub = port.publicKeyOf(from) ?: return
        // A Yes over an older version of the card (before a Fix) does not verify and is ignored.
        if (!Crypto.verify(pub, Canonical.bytes(card.deal), sig)) return
        val updated = card.copy(peerSig = sig)
        put(updated)
        maybeSave(updated)
    }

    private fun maybeSave(card: Card) {
        val mine = card.mySig ?: return
        val theirs = card.peerSig ?: return
        val peer = card.peerId ?: return
        val pub = port.publicKeyOf(peer) ?: return
        if (!Crypto.verify(pub, Canonical.bytes(card.deal), theirs)) return
        val d = card.deal
        val iOwn = d.ownerId == port.myId
        val deal = Deal(
            id = d.id, ownerId = d.ownerId, receiverId = d.receiverId, item = d.item, dueIso = d.dueIso,
            createdAt = d.createdAt, sourceText = d.sourceText, photoSha256 = d.photoSha256,
            photoLabels = card.photoLabels.joinToString(LABEL_SEPARATOR).ifEmpty { null },
            status = DealStatus.SIGNED,
            ownerSig = if (iOwn) mine else theirs,
            receiverSig = if (iOwn) theirs else mine,
        )
        put(card.copy(status = CardStatus.SIGNED))
        scope.launch {
            port.save(deal)
            port.event(DealEvent.Signed(deal))
        }
        port.send(peer, Ack(d.id))
    }

    private fun onDone(from: String, done: Done) {
        scope.launch {
            val deal = port.load(done.dealId) ?: return@launch
            if (deal.status != DealStatus.SIGNED || deal.receiverId != from || deal.ownerId != port.myId) return@launch
            val pub = port.publicKeyOf(from) ?: return@launch
            if (!Crypto.verify(pub, Canonical.doneBytes(deal.wire()), done.sig)) return@launch
            val finished = deal.copy(status = DealStatus.DONE, doneSig = done.sig, doneAt = clock())
            port.save(finished)
            port.event(DealEvent.Finished(finished))
        }
    }

    /**
     * The peer still lists [Ping.openDealIds] as open: resend Done for any we finished while apart, and
     * report the deals still open on both phones (meet-again).
     */
    private fun onPing(from: String, ping: Ping) {
        scope.launch {
            val bothOpen = port.openDealsWith(from).filter { it.status == DealStatus.SIGNED && it.id in ping.openDealIds }
            if (bothOpen.isNotEmpty()) port.event(DealEvent.MeetAgain(from, bothOpen))
            ping.openDealIds.forEach { id ->
                val deal = port.load(id) ?: return@forEach
                val sig = deal.doneSig
                if (deal.status == DealStatus.DONE && sig != null && deal.receiverId == port.myId && deal.ownerId == from) {
                    port.send(from, Done(id, sig))
                }
            }
        }
    }

    private fun sendDraft(card: Card) {
        val peer = card.peerId ?: return
        val sent = port.send(peer, Draft(card.deal, card.clockTime, card.photoLabels))
        val shown = if (sent) card else card.copy(status = CardStatus.NOT_SENT)
        put(shown)
        port.event(DealEvent.Arrived(shown, fromPeer = false))
    }

    private fun find(id: String) = _cards.value.firstOrNull { it.deal.id == id }

    private fun put(card: Card) = _cards.update { list ->
        val rest = list.filterNot { it.deal.id == card.deal.id }
        listOf(card) + rest
    }

    companion object {
        const val YES = "yes"
        const val NO = "no"
        const val FIELD_ITEM = "item"
        const val FIELD_DUE = "dueIso"
        const val FIELD_CLOCK = "clockTime"
        const val FIELD_PHOTO = "photoSha256"
        const val FIELD_LABELS = "photoLabels"
        const val LABEL_SEPARATOR = "|"
        const val MAX_LABELS = 3
        const val MAX_LABEL = 40
        const val MAX_ITEM = 120
        const val MAX_SOURCE = 300
        private const val ID_BYTES = 16
        private val ID = Regex("^[0-9a-f]{32}$")
        private val SHA256 = Regex("^[0-9a-f]{64}$")

        fun cleanLabels(labels: List<String>): List<String> =
            labels.map { it.replace(LABEL_SEPARATOR, " ").trim().take(MAX_LABEL) }.filter { it.isNotEmpty() }.distinct().take(MAX_LABELS)
    }
}

/** The signed fields of a stored deal, as on the wire. */
fun Deal.wire() = DealWire(id, ownerId, receiverId, item, dueIso, createdAt, sourceText, photoSha256)
