package com.kairos.handshake.link

import kotlinx.serialization.json.Json

/** JSON codec for link messages and the QR payload. Not used for signing (canonical bytes are built explicitly). */
object MessageCodec {
    /** Nearby BYTES payloads are capped at 32 KB; ours stay far below. */
    const val MAX_BYTES = 16 * 1024

    val json = Json {
        classDiscriminator = "type"
        encodeDefaults = true
        explicitNulls = false
        ignoreUnknownKeys = true
    }

    fun encode(message: Message): ByteArray =
        json.encodeToString(Message.serializer(), message).toByteArray(Charsets.UTF_8)

    /** Null for anything that is too big or not a known message. */
    fun decode(bytes: ByteArray): Message? {
        if (bytes.size > MAX_BYTES) return null
        return runCatching { json.decodeFromString(Message.serializer(), bytes.toString(Charsets.UTF_8)) }.getOrNull()
    }
}
