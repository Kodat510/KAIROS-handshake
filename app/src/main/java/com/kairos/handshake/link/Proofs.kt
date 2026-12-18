package com.kairos.handshake.link

import com.kairos.handshake.identity.Crypto

/** Exact byte strings that the table handshake MACs and signs. Both sides must build them the same way. */
object Proofs {
    fun helloMac(sessionId: String, hostNonce: String, id: String, pub: String) =
        Crypto.utf8("HS-HELLO|$sessionId|$hostNonce|$id|$pub")

    fun helloSig(sessionId: String, hostNonce: String, id: String) =
        Crypto.utf8("HS-HELLO|$sessionId|$hostNonce|$id")

    fun welcomeSig(sessionId: String, joinerNonce: String, hostId: String) =
        Crypto.utf8("HS-WELCOME|$sessionId|$joinerNonce|$hostId")

    fun authSig(sessionId: String, peerNonce: String, ownId: String) =
        Crypto.utf8("HS-AUTH|$sessionId|$peerNonce|$ownId")
}
