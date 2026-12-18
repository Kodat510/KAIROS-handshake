package com.kairos.handshake.link

/** Sends bytes to one endpoint. There is deliberately no multi-endpoint send: [Router] decides who gets what. */
fun interface Transport {
    fun send(endpointId: String, bytes: ByteArray)
}
