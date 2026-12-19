package com.kairos.handshake.link

import com.kairos.handshake.identity.Crypto
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * End-to-end sealing of point-to-point messages between two table members.
 *
 * Nearby's own encryption ends at whoever is on the other side of the radio link, and the NDSS 2019
 * "Nearby Threats" paper shows an attacker in range can relay between two phones. So every direct
 * message after authentication is sealed with AES-256-GCM under a key only the two members can derive:
 * HMAC-SHA256(sessionSecret, "HS-PAIR|sessionId|smallerId|largerId"). The QR secret never travels over
 * the radio, so a relay sees only ciphertext and cannot alter it. The associated data binds the
 * sender and receiver, so a message cannot be replayed in the other direction.
 */
object Seal {
    private const val NONCE_BYTES = 12
    private const val TAG_BITS = 128

    fun pairKey(sessionSecret: ByteArray, sessionId: String, a: String, b: String): ByteArray {
        val (lo, hi) = if (a < b) a to b else b to a
        return Crypto.hmac(sessionSecret, Crypto.utf8("HS-PAIR|$sessionId|$lo|$hi"))
    }

    fun seal(key: ByteArray, sessionId: String, from: String, to: String, plain: ByteArray): Sealed {
        val nonce = Crypto.randomBytes(NONCE_BYTES)
        val cipher = cipher(Cipher.ENCRYPT_MODE, key, nonce)
        cipher.updateAAD(aad(sessionId, from, to))
        return Sealed(from = from, nonce = Crypto.b64(nonce), ct = Crypto.b64(cipher.doFinal(plain)))
    }

    /** The plaintext, or null if the message was not sealed by [from] for [to] under [key]. Never throws. */
    fun open(key: ByteArray, sessionId: String, to: String, sealed: Sealed): ByteArray? = runCatching {
        val cipher = cipher(Cipher.DECRYPT_MODE, key, Crypto.unb64(sealed.nonce))
        cipher.updateAAD(aad(sessionId, sealed.from, to))
        cipher.doFinal(Crypto.unb64(sealed.ct))
    }.getOrNull()

    private fun aad(sessionId: String, from: String, to: String) = Crypto.utf8("HS-SEAL|$sessionId|$from|$to")

    private fun cipher(mode: Int, key: ByteArray, nonce: ByteArray) = Cipher.getInstance("AES/GCM/NoPadding").apply {
        init(mode, SecretKeySpec(key, "AES"), GCMParameterSpec(TAG_BITS, nonce))
    }
}
