package com.kairos.handshake.link

/** What [TableSession] needs from the radio layer. Implemented by [NearbyLink], and by a fake in tests. */
interface LinkControl : Transport {
    fun startAdvertising(endpointName: String)
    fun startDiscovery()
    fun stopDiscovery()
    fun requestConnection(localEndpointName: String, endpointId: String)
    fun acceptConnection(endpointId: String)
    fun rejectConnection(endpointId: String)
    fun disconnect(endpointId: String)
    fun stopAll()
}

/** Radio events, delivered on one thread (the main thread on Android). */
interface LinkEvents {
    fun onEndpointFound(endpointId: String, endpointName: String)
    fun onEndpointLost(endpointId: String)
    fun onConnectionInitiated(endpointId: String, endpointName: String)
    fun onConnected(endpointId: String)
    fun onConnectionFailed(endpointId: String)
    fun onDisconnected(endpointId: String)
    fun onBytes(endpointId: String, bytes: ByteArray)
    /** A line for the link log: every Nearby call result and callback, with its status code. */
    fun onLinkLog(what: String)
}
