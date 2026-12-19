package com.kairos.handshake.link

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

data class RadioTestState(
    val running: Boolean = false,
    val peer: String? = null,
    val connected: Boolean = false,
    val pings: Int = 0,
    val lastRttMs: Long? = null,
    val log: List<LogLine> = emptyList(),
)

/**
 * Plain Nearby advertise, discover and connect between two phones, with no table, QR, keys or roster.
 * If this works and a table does not, the problem is in the session; if this fails, it is the radios.
 *
 * Both phones advertise `RT.<short id>` and discover. The phone with the smaller id connects; both
 * accept. Each side then sends a ping every [PING_EVERY_MS] (a [TestText], point to point through a
 * [Router]) and the other echoes it, which gives a round trip time. Nothing else is sent.
 *
 * Not thread safe: call it and deliver [LinkEvents] on one thread.
 */
class RadioTest(
    private val link: LinkControl,
    private val shortId: () -> String,
    private val schedule: (delayMs: Long, action: () -> Unit) -> Unit,
    private val clock: () -> Long = System::currentTimeMillis,
) : LinkEvents {
    private val router = Router(link)
    private val _state = MutableStateFlow(RadioTestState())
    val state: StateFlow<RadioTestState> = _state.asStateFlow()

    private var generation = 0
    private var peerEndpoint: String? = null
    private val sentAt = HashMap<Int, Long>()
    private var nextPing = 0

    private val myName get() = PREFIX + shortId()

    fun start() {
        generation++
        reset()
        _state.value = RadioTestState(running = true, log = _state.value.log)
        log("Radio test started as $myName")
        link.startAdvertising(myName)
        link.startDiscovery()
    }

    fun stop() {
        generation++
        link.stopAll()
        reset()
        log("Radio test stopped")
        _state.update { it.copy(running = false, connected = false, peer = null) }
    }

    override fun onEndpointFound(endpointId: String, endpointName: String) {
        if (!state.value.running || !endpointName.startsWith(PREFIX) || peerEndpoint != null) return
        val theirId = endpointName.removePrefix(PREFIX)
        _state.update { it.copy(peer = theirId) }
        if (shortId() < theirId) {
            log("Found $endpointName, connecting")
            peerEndpoint = endpointId
            link.stopDiscovery()
            link.requestConnection(myName, endpointId)
        } else {
            log("Found $endpointName, waiting for it to connect")
        }
    }

    override fun onEndpointLost(endpointId: String) = Unit

    override fun onConnectionInitiated(endpointId: String, endpointName: String) {
        if (state.value.running && endpointName.startsWith(PREFIX)) {
            peerEndpoint = endpointId
            link.acceptConnection(endpointId)
        } else {
            link.rejectConnection(endpointId)
        }
    }

    override fun onConnected(endpointId: String) {
        if (endpointId != peerEndpoint) return
        router.bind(PEER, endpointId)
        _state.update { it.copy(connected = true) }
        log("Connected. Sending pings.")
        ping(generation)
    }

    override fun onConnectionFailed(endpointId: String) {
        if (endpointId != peerEndpoint) return
        peerEndpoint = null
        log("Connection failed. Discovering again.")
        if (state.value.running) link.startDiscovery()
    }

    override fun onDisconnected(endpointId: String) {
        if (endpointId != peerEndpoint) return
        router.clear()
        peerEndpoint = null
        _state.update { it.copy(connected = false) }
        log("Disconnected. Discovering again.")
        if (state.value.running) link.startDiscovery()
    }

    override fun onBytes(endpointId: String, bytes: ByteArray) {
        if (endpointId != peerEndpoint) return
        val text = (MessageCodec.decode(bytes) as? TestText)?.text ?: return
        when {
            text.startsWith(PING) -> router.sendTo(PEER, TestText(PONG + text.removePrefix(PING)))
            text.startsWith(PONG) -> {
                val n = text.removePrefix(PONG).toIntOrNull() ?: return
                val rtt = sentAt.remove(n)?.let { clock() - it } ?: return
                log("Pong $n, round trip $rtt ms")
                _state.update { it.copy(pings = it.pings + 1, lastRttMs = rtt) }
            }
        }
    }

    override fun onLinkLog(what: String) = log(what)

    private fun ping(gen: Int) {
        if (gen != generation || !state.value.connected) return
        val n = nextPing++
        sentAt[n] = clock()
        router.sendTo(PEER, TestText("$PING$n"))
        schedule(PING_EVERY_MS) { ping(gen) }
    }

    private fun reset() {
        router.clear()
        peerEndpoint = null
        sentAt.clear()
        nextPing = 0
    }

    private fun log(text: String) =
        _state.update { it.copy(log = (listOf(LogLine(clock(), text)) + it.log).take(MAX_LOG)) }

    companion object {
        const val PREFIX = "RT."
        private const val PEER = "radio-test-peer"
        private const val PING = "radio-ping:"
        private const val PONG = "radio-pong:"
        private const val PING_EVERY_MS = 2_000L
        private const val MAX_LOG = 300
    }
}
