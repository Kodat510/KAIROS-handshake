package com.kairos.handshake.link

import com.kairos.handshake.identity.Crypto
import com.kairos.handshake.identity.LocalIdentity
import com.kairos.handshake.identity.Signer
import com.kairos.handshake.pair.TableInvite
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

enum class Phase { IDLE, HOSTING, JOINING, JOINED }

data class LogLine(val ts: Long, val text: String)

data class TableState(
    val phase: Phase = Phase.IDLE,
    /** Only on the host: what the QR shows. */
    val invite: TableInvite? = null,
    val hostId: String? = null,
    val hostName: String? = null,
    val roster: List<RosterMember> = emptyList(),
    /** Member ids with an authenticated link from this phone. */
    val linked: Set<String> = emptySet(),
    val log: List<LogLine> = emptyList(),
)

/**
 * A table of up to [MAX_MEMBERS] phones over Nearby P2P_CLUSTER.
 *
 * Host: advertises `<sessionId>.H`, challenges each joiner, checks the HMAC of the session secret and the
 * joiner's signature, answers with its own signature, then broadcasts the roster.
 * Members: connect to the host, then to each other (smaller id requests), and authenticate each member link
 * with signatures checked against roster keys. Only authenticated links are bound in [router].
 *
 * Not thread safe: call it and deliver [LinkEvents] on one thread.
 */
class TableSession(
    private val link: LinkControl,
    private val signer: Signer,
    private val identity: () -> LocalIdentity,
    private val schedule: (delayMs: Long, action: () -> Unit) -> Unit,
    private val clock: () -> Long = System::currentTimeMillis,
    private val onRoster: (List<RosterMember>) -> Unit = {},
) : LinkEvents {

    val router = Router(link)

    /** Direct messages (deal protocol) from authenticated members, already unsealed. */
    var onDirect: ((memberId: String, message: DirectMessage) -> Unit)? = null

    /** SPEAKING events from authenticated members, with the local time they arrived. */
    var onSpeaking: ((memberId: String, message: Speaking, receivedAt: Long) -> Unit)? = null

    private val _state = MutableStateFlow(TableState())
    val state: StateFlow<TableState> = _state.asStateFlow()

    private lateinit var me: LocalIdentity
    private var invite: TableInvite? = null
    private var hostId: String? = null
    private var hostEndpoint: String? = null
    private var joinNonce: String? = null
    private var hostRetryPending = false
    /** Bumped on every join, so a watchdog from an earlier join stops. */
    private var joinGeneration = 0
    private var roster: List<RosterMember> = emptyList()

    private val endpointNames = HashMap<String, String>()
    private val connected = HashSet<String>()
    private val requested = HashSet<String>()
    private val hostChallenges = HashMap<String, String>()
    private val authNonces = HashMap<String, String>()
    private val claimedIds = HashMap<String, String>()
    private val waitingAuth = HashMap<String, Auth>()

    private val sessionId get() = invite?.sessionId
    private val myEndpointName get() = "$sessionId.${me.shortId}"
    private val phase get() = _state.value.phase

    // Actions

    fun startTable(): TableInvite {
        reset()
        me = identity()
        val created = TableInvite.create(me.name, me.publicKeyB64)
        invite = created
        hostId = me.id
        roster = listOf(me.asMember())
        link.startAdvertising("${created.sessionId}.$HOST_TAG")
        _state.update { it.copy(phase = Phase.HOSTING, invite = created, hostId = me.id, hostName = me.name, roster = roster) }
        log("Table started. Waiting for phones.")
        return created
    }

    fun join(tableInvite: TableInvite) {
        reset()
        me = identity()
        invite = tableInvite
        link.startDiscovery()
        _state.update { it.copy(phase = Phase.JOINING, hostName = tableInvite.hostName) }
        log("Looking for ${tableInvite.hostName}'s table")
        watchJoin(++joinGeneration)
    }

    /** Some phones' discovery stalls: while the host is not found, restart discovery every [SEARCH_RESTART_MS]. */
    private fun watchJoin(generation: Int) {
        schedule(SEARCH_RESTART_MS) {
            if (generation != joinGeneration || phase != Phase.JOINING) return@schedule
            if (hostEndpoint == null && !hostRetryPending) {
                log("Host not found yet. Searching again. Check Bluetooth and Wi-Fi on both phones.")
                link.stopDiscovery()
                link.startDiscovery()
            }
            watchJoin(generation)
        }
    }

    fun leave() {
        joinGeneration++
        log("Left the table")
        link.stopAll()
        reset()
        // The log stays, so a failed join can still be copied after leaving.
        _state.value = TableState(log = _state.value.log)
    }

    /** Debug: one test message to one member, point to point. */
    fun sendTest(memberId: String): Boolean {
        if (phase == Phase.IDLE) return false
        val name = nameOf(memberId)
        val sent = sendDirect(memberId, TestText("Test from ${me.name}"))
        log(if (sent) "TX TEST to $name (endpoint ${router.endpointOf(memberId)})" else "Not sent: no link to $name")
        return sent
    }

    /**
     * Seals [message] for [memberId] ([Seal]) and sends it to that one member's endpoint.
     * False, and nothing sent, if there is no authenticated link to them.
     */
    fun sendDirect(memberId: String, message: DirectMessage): Boolean {
        require(message !is HandshakeMessage && message !is Sealed) { "only deal and test messages are sealed" }
        val sid = sessionId ?: return false
        val table = invite ?: return false
        if (router.endpointOf(memberId) == null) return false
        val key = Seal.pairKey(table.secretBytes, sid, me.id, memberId)
        return router.sendTo(memberId, Seal.seal(key, sid, me.id, memberId, MessageCodec.encode(message)))
    }

    /** Debug: a SPEAKING level to every linked phone. */
    fun pingSpeaking(): Int {
        if (phase == Phase.IDLE) return 0
        val now = clock()
        val count = router.broadcast(Speaking(startMs = now - 800, endMs = now, rms = 0.42f, ownerMatched = true))
        log("TX SPEAKING to $count phones")
        return count
    }

    // Link events

    override fun onEndpointFound(endpointId: String, endpointName: String) {
        val sid = sessionId ?: return
        if (!endpointName.startsWith("$sid.")) return
        endpointNames[endpointId] = endpointName
        if (phase == Phase.JOINING && endpointName == "$sid.$HOST_TAG") {
            // A host found again under a new endpoint id replaces the old one, unless we are already linked.
            val current = hostEndpoint
            if (current != null && (current == endpointId || current in connected || current in requested)) return
            log("Found ${invite?.hostName}'s table, connecting")
            hostEndpoint = endpointId
            // Discovering while connecting makes Bluetooth connections fail on many phones.
            link.stopDiscovery()
            request(endpointId)
        } else {
            maybeConnectMember(endpointId)
        }
    }

    override fun onEndpointLost(endpointId: String) {
        if (endpointId in connected) return
        requested.remove(endpointId)
        endpointNames.remove(endpointId)
        if (endpointId == hostEndpoint && phase == Phase.JOINING) hostEndpoint = null
    }

    override fun onConnectionInitiated(endpointId: String, endpointName: String) {
        val sid = sessionId
        if (sid != null && endpointName.startsWith("$sid.")) {
            endpointNames[endpointId] = endpointName
            link.acceptConnection(endpointId)
        } else {
            link.rejectConnection(endpointId)
        }
    }

    override fun onConnected(endpointId: String) {
        connected += endpointId
        requested.remove(endpointId)
        schedule(AUTH_TIMEOUT_MS) {
            if (endpointId in connected && router.memberAt(endpointId) == null) {
                drop(endpointId, "authentication timed out")
            }
        }
        when {
            phase == Phase.HOSTING -> {
                val nonce = newNonce()
                hostChallenges[endpointId] = nonce
                router.sendHandshake(endpointId, Challenge(nonce))
            }
            endpointId == hostEndpoint -> Unit // wait for CHALLENGE
            else -> sendAuth(endpointId)
        }
    }

    override fun onConnectionFailed(endpointId: String) {
        requested.remove(endpointId)
        if (endpointId == hostEndpoint && phase == Phase.JOINING) {
            retryHost()
        } else {
            retryMember(endpointId)
        }
    }

    override fun onDisconnected(endpointId: String) {
        connected.remove(endpointId)
        requested.remove(endpointId)
        hostChallenges.remove(endpointId)
        authNonces.remove(endpointId)
        claimedIds.remove(endpointId)
        waitingAuth.remove(endpointId)
        val member = router.unbindEndpoint(endpointId)
        if (member != null) log("${nameOf(member)} disconnected")
        if (endpointId == hostEndpoint && phase == Phase.JOINING) {
            joinNonce = null
            retryHost()
        } else {
            retryMember(endpointId)
        }
        publishLinks()
    }

    override fun onLinkLog(what: String) = log(what)

    override fun onBytes(endpointId: String, bytes: ByteArray) {
        val message = MessageCodec.decode(bytes)
        if (message == null) {
            log("Dropped unreadable payload from endpoint $endpointId")
            return
        }
        val from = router.memberAt(endpointId)
        log("RX ${typeOf(message)} from ${from?.let(::nameOf) ?: "endpoint $endpointId"}")
        when (message) {
            is Challenge -> onChallenge(endpointId, message)
            is Hello -> onHello(endpointId, message)
            is Welcome -> onWelcome(endpointId, message)
            is Auth -> onAuth(endpointId, message)
            is AuthProof -> onAuthProof(endpointId, message)
            is Roster -> onRosterMessage(endpointId, message)
            is Speaking -> if (from != null) onSpeaking?.invoke(from, message, clock())
            is Sealed -> if (from != null) openSealed(from, message) else log("Ignored SEALED: endpoint not authenticated")
            // Everything else is only accepted from an authenticated member.
            else -> if (from == null) log("Ignored ${typeOf(message)}: endpoint not authenticated")
        }
    }

    private fun openSealed(from: String, sealed: Sealed) {
        val sid = sessionId ?: return
        val table = invite ?: return
        val key = Seal.pairKey(table.secretBytes, sid, me.id, from)
        // The claimed sender must be the authenticated member on this endpoint.
        val plain = if (sealed.from == from) Seal.open(key, sid, me.id, sealed) else null
        val inner = plain?.let(MessageCodec::decode)
        if (inner !is DirectMessage || inner is HandshakeMessage || inner is Sealed) {
            log("Dropped a sealed message from ${nameOf(from)} that did not open")
            return
        }
        log("RX ${typeOf(inner)} from ${nameOf(from)}")
        if (inner !is TestText) onDirect?.invoke(from, inner)
    }

    /** Roster key of a member, for checking their deal signatures. */
    fun publicKeyOf(memberId: String): String? = roster.firstOrNull { it.id == memberId }?.pub

    fun nameOfMember(memberId: String): String? = roster.firstOrNull { it.id == memberId }?.name

    // Handshake

    private fun onChallenge(endpointId: String, challenge: Challenge) {
        val sid = sessionId ?: return
        val table = invite ?: return
        if (phase != Phase.JOINING || endpointId != hostEndpoint) return
        val nonce = newNonce()
        joinNonce = nonce
        val mac = Crypto.b64(Crypto.hmac(table.secretBytes, Proofs.helloMac(sid, challenge.nonce, me.id, me.publicKeyB64)))
        val sig = signer.sign(Proofs.helloSig(sid, challenge.nonce, me.id))
        router.sendHandshake(endpointId, Hello(me.id, me.name, me.publicKeyB64, nonce, mac, sig))
    }

    private fun onHello(endpointId: String, hello: Hello) {
        val sid = sessionId ?: return
        val table = invite ?: return
        if (phase != Phase.HOSTING) return
        val challenge = hostChallenges.remove(endpointId) ?: return drop(endpointId, "HELLO without challenge")
        val existing = roster.firstOrNull { it.id == hello.id }
        val problem = when {
            !LocalIdentity.isValidId(hello.id) || hello.id == me.id -> "bad id"
            hello.name.isBlank() || hello.name.length > LocalIdentity.MAX_NAME_LENGTH -> "bad name"
            !Crypto.macMatches(
                Crypto.hmac(table.secretBytes, Proofs.helloMac(sid, challenge, hello.id, hello.pub)),
                hello.mac,
            ) -> "wrong table secret"
            !Crypto.verify(hello.pub, Proofs.helloSig(sid, challenge, hello.id), hello.sig) -> "bad signature"
            existing != null && existing.pub != hello.pub -> "id already used by another key"
            existing == null && roster.size >= MAX_MEMBERS -> "table is full"
            else -> null
        }
        if (problem != null) return drop(endpointId, "Join rejected: $problem")

        router.bind(hello.id, endpointId)
        roster = roster.filterNot { it.id == hello.id } + RosterMember(hello.id, hello.name, hello.pub)
        router.sendHandshake(endpointId, Welcome(me.id, signer.sign(Proofs.welcomeSig(sid, hello.nonce, me.id))))
        log("${hello.name} joined")
        router.broadcast(Roster(sid, roster))
        publishRoster()
    }

    private fun onWelcome(endpointId: String, welcome: Welcome) {
        val sid = sessionId ?: return
        val table = invite ?: return
        val nonce = joinNonce
        if (phase != Phase.JOINING || endpointId != hostEndpoint || nonce == null) return
        val valid = LocalIdentity.isValidId(welcome.hostId) &&
            Crypto.verify(table.hostPub, Proofs.welcomeSig(sid, nonce, welcome.hostId), welcome.sig)
        if (!valid) return drop(endpointId, "Host signature did not match the QR")
        hostId = welcome.hostId
        router.bind(welcome.hostId, endpointId)
        _state.update { it.copy(phase = Phase.JOINED, hostId = welcome.hostId) }
        link.startAdvertising(myEndpointName)
        link.startDiscovery() // find the other members for the mesh
        log("Joined ${table.hostName}'s table")
        publishLinks()
    }

    private fun onRosterMessage(endpointId: String, message: Roster) {
        val table = invite ?: return
        val fromHost = hostId != null && router.memberAt(endpointId) == hostId
        val valid = phase == Phase.JOINED && fromHost && message.sessionId == table.sessionId &&
            message.members.size <= MAX_MEMBERS &&
            message.members.any { it.id == hostId && it.pub == table.hostPub } &&
            message.members.any { it.id == me.id && it.pub == me.publicKeyB64 }
        if (!valid) {
            log("Ignored roster that did not come from the host")
            return
        }
        roster = message.members
        publishRoster()
        waitingAuth.entries.toList().forEach { (endpoint, auth) ->
            waitingAuth.remove(endpoint)
            onAuth(endpoint, auth)
        }
        endpointNames.keys.toList().forEach(::maybeConnectMember)
    }

    private fun onAuth(endpointId: String, auth: Auth) {
        val sid = sessionId ?: return
        if (phase != Phase.JOINED || endpointId == hostEndpoint) return
        val member = roster.firstOrNull { it.id == auth.id }
        if (member == null) {
            waitingAuth[endpointId] = auth // roster update may still be on its way
            return
        }
        if (endpointNames[endpointId] != "$sid.${auth.id.take(LocalIdentity.SHORT_ID_LENGTH)}" || auth.id == me.id) {
            return drop(endpointId, "AUTH id does not match the endpoint")
        }
        claimedIds[endpointId] = auth.id
        // Their AUTH can arrive before our own connected callback: answer with ours first.
        if (endpointId !in authNonces) sendAuth(endpointId)
        router.sendHandshake(endpointId, AuthProof(signer.sign(Proofs.authSig(sid, auth.nonce, me.id))))
    }

    private fun onAuthProof(endpointId: String, proof: AuthProof) {
        val sid = sessionId ?: return
        val claimed = claimedIds[endpointId] ?: return
        val nonce = authNonces[endpointId] ?: return
        val member = roster.firstOrNull { it.id == claimed } ?: return
        if (!Crypto.verify(member.pub, Proofs.authSig(sid, nonce, claimed), proof.sig)) {
            return drop(endpointId, "Member signature did not match the roster")
        }
        router.bind(claimed, endpointId)
        log("Linked to ${member.name}")
        publishLinks()
    }

    // Helpers

    private fun maybeConnectMember(endpointId: String) {
        val sid = sessionId ?: return
        if (phase != Phase.JOINED) return
        val short = endpointNames[endpointId]?.removePrefix("$sid.") ?: return
        if (short == HOST_TAG) return
        val member = roster.firstOrNull { it.id.take(LocalIdentity.SHORT_ID_LENGTH) == short } ?: return
        if (member.id == me.id || member.id == hostId) return
        if (router.endpointOf(member.id) != null || endpointId in requested || endpointId in connected) return
        if (me.id < member.id) request(endpointId) // the larger id waits for the incoming request
    }

    private fun sendAuth(endpointId: String) {
        if (endpointId in authNonces) return
        val nonce = newNonce()
        authNonces[endpointId] = nonce
        router.sendHandshake(endpointId, Auth(me.id, nonce))
    }

    /** One pending retry at a time: discover the host again, it may come back under a new endpoint id. */
    private fun retryHost() {
        if (hostRetryPending) return
        hostRetryPending = true
        hostEndpoint = null
        log("Could not reach the host, retrying")
        schedule(RETRY_MS) {
            hostRetryPending = false
            if (phase == Phase.JOINING && hostEndpoint == null) {
                link.stopDiscovery()
                link.startDiscovery()
            }
        }
    }

    private fun retryMember(endpointId: String) {
        if (phase != Phase.JOINED || endpointId !in endpointNames) return
        schedule(RETRY_MS) { maybeConnectMember(endpointId) }
    }

    private fun request(endpointId: String) {
        requested += endpointId
        link.requestConnection(myEndpointName, endpointId)
    }

    private fun drop(endpointId: String, reason: String) {
        log(reason)
        link.disconnect(endpointId)
        onDisconnected(endpointId)
    }

    private fun publishRoster() {
        _state.update { it.copy(roster = roster) }
        publishLinks()
        onRoster(roster)
    }

    private fun publishLinks() = _state.update { it.copy(linked = router.linkedMembers()) }

    private fun reset() {
        router.clear()
        invite = null
        hostId = null
        hostEndpoint = null
        joinNonce = null
        hostRetryPending = false
        roster = emptyList()
        listOf(endpointNames, hostChallenges, authNonces, claimedIds, waitingAuth).forEach { it.clear() }
        connected.clear()
        requested.clear()
    }

    private fun nameOf(memberId: String) = roster.firstOrNull { it.id == memberId }?.name ?: memberId.take(8)

    private fun log(text: String) =
        _state.update { it.copy(log = (listOf(LogLine(clock(), text)) + it.log).take(MAX_LOG)) }

    private fun newNonce() = Crypto.b64url(Crypto.randomBytes(NONCE_BYTES))

    private fun LocalIdentity.asMember() = RosterMember(id, name, publicKeyB64)

    companion object {
        const val SERVICE_ID = "com.kairos.handshake"
        const val MAX_MEMBERS = 5
        const val HOST_TAG = "H"
        const val AUTH_TIMEOUT_MS = 15_000L
        private const val RETRY_MS = 2_000L
        private const val SEARCH_RESTART_MS = 12_000L
        private const val NONCE_BYTES = 16
        private const val MAX_LOG = 300

        fun typeOf(message: Message): String = when (message) {
            is Roster -> "ROSTER"
            is Speaking -> "SPEAKING"
            is Challenge -> "CHALLENGE"
            is Hello -> "HELLO"
            is Welcome -> "WELCOME"
            is Auth -> "AUTH"
            is AuthProof -> "AUTH_PROOF"
            is TestText -> "TEST"
            is Sealed -> "SEALED"
            is Draft -> "DRAFT"
            is Fix -> "FIX"
            is Tap -> "TAP"
            is Ack -> "ACK"
            is Done -> "DONE"
            is Ping -> "PING"
        }
    }
}
