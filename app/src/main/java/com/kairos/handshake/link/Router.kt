package com.kairos.handshake.link

/**
 * The only way to send on the link.
 *
 * - [broadcast] takes only [BroadcastMessage] (ROSTER, SPEAKING) and sends it to every authenticated member.
 * - [sendTo] takes only [DirectMessage] and sends it to exactly one authenticated member's endpoint.
 * - [sendHandshake] takes only [HandshakeMessage] and sends it to one endpoint that is still authenticating.
 *
 * There is no relay and no fallback between paths: a direct message to an unknown member is not sent at all.
 */
class Router(private val transport: Transport) {
    private val endpointByMember = LinkedHashMap<String, String>()

    @Synchronized
    fun bind(memberId: String, endpointId: String) {
        endpointByMember.entries.removeAll { it.value == endpointId }
        endpointByMember[memberId] = endpointId
    }

    @Synchronized
    fun unbindEndpoint(endpointId: String): String? {
        val member = endpointByMember.entries.firstOrNull { it.value == endpointId }?.key ?: return null
        endpointByMember.remove(member)
        return member
    }

    @Synchronized
    fun clear() = endpointByMember.clear()

    @Synchronized
    fun memberAt(endpointId: String): String? = endpointByMember.entries.firstOrNull { it.value == endpointId }?.key

    @Synchronized
    fun endpointOf(memberId: String): String? = endpointByMember[memberId]

    @Synchronized
    fun linkedMembers(): Set<String> = endpointByMember.keys.toSet()

    /** Returns how many phones it was sent to. */
    fun broadcast(message: BroadcastMessage): Int {
        val bytes = MessageCodec.encode(message)
        val targets = synchronized(this) { endpointByMember.values.toList() }
        targets.forEach { transport.send(it, bytes) }
        return targets.size
    }

    /** Returns false, and sends nothing, if [memberId] has no authenticated link. */
    fun sendTo(memberId: String, message: DirectMessage): Boolean {
        val endpoint = endpointOf(memberId) ?: return false
        transport.send(endpoint, MessageCodec.encode(message))
        return true
    }

    fun sendHandshake(endpointId: String, message: HandshakeMessage) {
        transport.send(endpointId, MessageCodec.encode(message))
    }

    /**
     * Generic entry point for callers holding a [Message]. A broadcast type must have no target;
     * a direct type must have one. Anything else is a programming error and sends nothing.
     */
    fun route(message: Message, toMemberId: String?): Boolean = when (message) {
        is BroadcastMessage -> {
            require(toMemberId == null) { "${message::class.simpleName} is broadcast only" }
            broadcast(message) > 0
        }
        is DirectMessage -> {
            requireNotNull(toMemberId) { "${message::class.simpleName} needs exactly one recipient" }
            sendTo(toMemberId, message)
        }
    }
}
