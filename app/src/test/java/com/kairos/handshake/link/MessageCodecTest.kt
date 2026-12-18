package com.kairos.handshake.link

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MessageCodecTest {
    private val all: List<Message> = listOf(
        Roster("sid", listOf(RosterMember("a".repeat(32), "Arun", "pub"))),
        Speaking(1, 2, 0.3f, true),
        Challenge("n"),
        Hello("id", "Priya", "pub", "n", "mac", "sig"),
        Welcome("host", "sig"),
        Auth("id", "n"),
        AuthProof("sig"),
        TestText("hi"),
        Draft(DealWire("d", "o", "r", "item", "2026-12-19T10:00", 5, "I'll do it", null)),
        Fix("d", mapOf("item" to "x")),
        Tap("d", "yes", "sig"),
        Ack("d"),
        Done("d", "sig"),
        Ping(listOf("d")),
    )

    @Test fun everyMessageRoundTrips() {
        all.forEach { assertEquals(it, MessageCodec.decode(MessageCodec.encode(it))) }
    }

    @Test fun jsonCarriesTypeVersionAndTimestamp() {
        all.forEach { message ->
            val obj = Json.parseToJsonElement(MessageCodec.encode(message).decodeToString()).jsonObject
            assertEquals(TableSession.typeOf(message), obj["type"]!!.jsonPrimitive.content)
            assertEquals("1", obj["v"]!!.jsonPrimitive.content)
            assertEquals(message.ts.toString(), obj["ts"]!!.jsonPrimitive.content)
        }
    }

    @Test fun garbageAndOversizedPayloadsDecodeToNull() {
        assertNull(MessageCodec.decode("not json".toByteArray()))
        assertNull(MessageCodec.decode("""{"type":"NOPE","v":1,"ts":0}""".toByteArray()))
        assertNull(MessageCodec.decode(ByteArray(MessageCodec.MAX_BYTES + 1) { 'a'.code.toByte() }))
    }
}
