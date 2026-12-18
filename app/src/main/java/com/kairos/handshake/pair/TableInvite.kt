package com.kairos.handshake.pair

import com.kairos.handshake.identity.Crypto
import com.kairos.handshake.identity.LocalIdentity
import com.kairos.handshake.link.MessageCodec
import kotlinx.serialization.Serializable

/** QR payload shown by the host: `{v, sessionId, sessionSecret, hostName, hostPub}`. */
@Serializable
data class TableInvite(
    val v: Int = VERSION,
    val sessionId: String,
    val sessionSecret: String,
    val hostName: String,
    val hostPub: String,
) {
    fun encode(): String = MessageCodec.json.encodeToString(serializer(), this)

    val secretBytes: ByteArray get() = Crypto.unb64url(sessionSecret)

    companion object {
        const val VERSION = 1
        private const val SESSION_ID_BYTES = 8
        private const val SECRET_BYTES = 16

        fun create(hostName: String, hostPub: String) = TableInvite(
            sessionId = Crypto.b64url(Crypto.randomBytes(SESSION_ID_BYTES)),
            sessionSecret = Crypto.b64url(Crypto.randomBytes(SECRET_BYTES)),
            hostName = hostName,
            hostPub = hostPub,
        )

        /** Null unless [text] is a well-formed version 1 invite with a parseable host key. */
        fun parse(text: String): TableInvite? {
            val invite = runCatching { MessageCodec.json.decodeFromString(serializer(), text) }.getOrNull()
                ?: return null
            val ok = invite.v == VERSION &&
                runCatching { Crypto.unb64url(invite.sessionId).size == SESSION_ID_BYTES }.getOrDefault(false) &&
                runCatching { Crypto.unb64url(invite.sessionSecret).size == SECRET_BYTES }.getOrDefault(false) &&
                invite.hostName.isNotBlank() && invite.hostName.length <= LocalIdentity.MAX_NAME_LENGTH &&
                runCatching { Crypto.publicKey(invite.hostPub) }.isSuccess
            return invite.takeIf { ok }
        }
    }
}
