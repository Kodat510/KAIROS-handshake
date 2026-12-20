package com.kairos.handshake.link

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

private fun now() = System.currentTimeMillis()

/** Every message on the link. JSON with `type`, `v`, `ts` (see [MessageCodec]). */
@Serializable
sealed interface Message {
    val v: Int
    val ts: Long
}

/** May go to every phone at the table. Only roster and speaking level: never text, audio or deal content. */
@Serializable
sealed interface BroadcastMessage : Message

/** Goes to exactly one endpoint. */
@Serializable
sealed interface DirectMessage : Message

/** Join and member authentication. Point to point, may be sent before the endpoint is authenticated. */
@Serializable
sealed interface HandshakeMessage : DirectMessage

@Serializable
data class RosterMember(val id: String, val name: String, val pub: String)

// Broadcast

@Serializable @SerialName("ROSTER")
data class Roster(
    val sessionId: String,
    val members: List<RosterMember>,
    override val v: Int = 1,
    override val ts: Long = now(),
) : BroadcastMessage

@Serializable @SerialName("SPEAKING")
data class Speaking(
    val startMs: Long,
    val endMs: Long,
    val rms: Float,
    val ownerMatched: Boolean,
    override val v: Int = 1,
    override val ts: Long = now(),
) : BroadcastMessage

// Handshake (point to point)

@Serializable @SerialName("CHALLENGE")
data class Challenge(
    val nonce: String,
    override val v: Int = 1,
    override val ts: Long = now(),
) : HandshakeMessage

@Serializable @SerialName("HELLO")
data class Hello(
    val id: String,
    val name: String,
    val pub: String,
    val nonce: String,
    val mac: String,
    val sig: String,
    override val v: Int = 1,
    override val ts: Long = now(),
) : HandshakeMessage

@Serializable @SerialName("WELCOME")
data class Welcome(
    val hostId: String,
    val sig: String,
    override val v: Int = 1,
    override val ts: Long = now(),
) : HandshakeMessage

@Serializable @SerialName("AUTH")
data class Auth(
    val id: String,
    val nonce: String,
    override val v: Int = 1,
    override val ts: Long = now(),
) : HandshakeMessage

@Serializable @SerialName("AUTH_PROOF")
data class AuthProof(
    val sig: String,
    override val v: Int = 1,
    override val ts: Long = now(),
) : HandshakeMessage

// Point to point between two authenticated members

/**
 * A direct message sealed for one member ([Seal]). Everything below travels inside one of these; the
 * inner message is never sent bare.
 */
@Serializable @SerialName("SEALED")
data class Sealed(
    val from: String,
    val nonce: String,
    val ct: String,
    override val v: Int = 1,
    override val ts: Long = now(),
) : DirectMessage

/** Debug-screen test message. Point to point only. */
@Serializable @SerialName("TEST")
data class TestText(
    val text: String,
    override val v: Int = 1,
    override val ts: Long = now(),
) : DirectMessage

@Serializable
data class DealWire(
    val id: String,
    val ownerId: String,
    val receiverId: String,
    val item: String,
    val dueIso: String? = null,
    val createdAt: Long,
    val sourceText: String,
    val photoSha256: String? = null,
)

@Serializable @SerialName("DRAFT")
data class Draft(
    val deal: DealWire,
    /** Whether [DealWire.dueIso] has a clock time; shown only, not signed. */
    val clockTime: Boolean = false,
    /** Labels of the attached photo; shown only, not signed (the photo's SHA-256 is). */
    val photoLabels: List<String> = emptyList(),
    override val v: Int = 1,
    override val ts: Long = now(),
) : DirectMessage

@Serializable @SerialName("FIX")
data class Fix(
    val dealId: String,
    val fields: Map<String, String>,
    override val v: Int = 1,
    override val ts: Long = now(),
) : DirectMessage

@Serializable @SerialName("TAP")
data class Tap(
    val dealId: String,
    val choice: String,
    val sig: String? = null,
    override val v: Int = 1,
    override val ts: Long = now(),
) : DirectMessage

@Serializable @SerialName("ACK")
data class Ack(
    val dealId: String,
    override val v: Int = 1,
    override val ts: Long = now(),
) : DirectMessage

@Serializable @SerialName("DONE")
data class Done(
    val dealId: String,
    val sig: String,
    override val v: Int = 1,
    override val ts: Long = now(),
) : DirectMessage

@Serializable @SerialName("PING")
data class Ping(
    val openDealIds: List<String>,
    override val v: Int = 1,
    override val ts: Long = now(),
) : DirectMessage
