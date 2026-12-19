package com.kairos.handshake.link

/**
 * In-memory stand-in for Nearby Connections. Each phone sees another phone's endpoint id as that phone's
 * node name. Events are queued and delivered in order by [run], like the single callback thread on Android.
 */
class FakeNearby {
    data class Delivery(val from: String, val to: String, val type: String)

    private val nodes = LinkedHashMap<String, Node>()
    private val queue = ArrayDeque<() -> Unit>()
    private val links = HashSet<Pair<String, String>>()
    private val accepted = HashSet<Pair<String, String>>()
    val deliveries = mutableListOf<Delivery>()

    /** Node ids whose next incoming connection request fails, as a flaky radio would. */
    val failNextRequestTo = HashSet<String>()

    /** Runs [action] after everything already queued, standing in for a delayed retry. */
    fun later(action: () -> Unit) = post(action)

    fun node(id: String): Node = Node(id).also { nodes[id] = it }

    fun run() {
        var steps = 0
        while (queue.isNotEmpty()) {
            check(++steps < 100_000) { "event loop did not settle" }
            queue.removeFirst().invoke()
        }
    }

    private fun post(action: () -> Unit) = queue.addLast(action)
    private fun key(a: String, b: String) = if (a < b) a to b else b to a

    inner class Node(val id: String) : LinkControl {
        lateinit var events: LinkEvents
        var advertisedName: String? = null
        var discovering = false

        override fun startAdvertising(endpointName: String) {
            advertisedName = endpointName
            nodes.values.filter { it.discovering && it !== this }.forEach { other ->
                post { other.events.onEndpointFound(id, endpointName) }
            }
        }

        override fun startDiscovery() {
            discovering = true
            nodes.values.filter { it !== this && it.advertisedName != null }.forEach { other ->
                post { events.onEndpointFound(other.id, other.advertisedName!!) }
            }
        }

        override fun stopDiscovery() {
            discovering = false
        }

        override fun requestConnection(localEndpointName: String, endpointId: String) {
            val target = nodes.getValue(endpointId)
            if (failNextRequestTo.remove(endpointId)) {
                post { events.onConnectionFailed(endpointId) }
                return
            }
            post { target.events.onConnectionInitiated(id, localEndpointName) }
            post { events.onConnectionInitiated(endpointId, target.advertisedName ?: endpointId) }
        }

        override fun acceptConnection(endpointId: String) {
            accepted += id to endpointId
            if ((endpointId to id) in accepted) {
                links += key(id, endpointId)
                val other = nodes.getValue(endpointId)
                post { events.onConnected(endpointId) }
                post { other.events.onConnected(id) }
            }
        }

        override fun rejectConnection(endpointId: String) {
            post { nodes.getValue(endpointId).events.onConnectionFailed(id) }
        }

        override fun disconnect(endpointId: String) {
            if (links.remove(key(id, endpointId))) {
                accepted.remove(id to endpointId)
                accepted.remove(endpointId to id)
                post { nodes.getValue(endpointId).events.onDisconnected(id) }
            }
        }

        override fun stopAll() {
            links.filter { id in it.toList() }.forEach { disconnect(if (it.first == id) it.second else it.first) }
            advertisedName = null
            discovering = false
        }

        override fun send(endpointId: String, bytes: ByteArray) {
            check(key(id, endpointId) in links) { "$id sent to $endpointId without a connection" }
            deliveries += Delivery(id, endpointId, TableSession.typeOf(MessageCodec.decode(bytes)!!))
            post { nodes.getValue(endpointId).events.onBytes(id, bytes) }
        }
    }
}
