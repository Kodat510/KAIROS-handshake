package com.kairos.handshake.deal

import com.kairos.handshake.link.DealWire
import org.junit.Assert.assertEquals
import org.junit.Test

class CanonicalTest {
    private val deal = DealWire(
        id = "0123", ownerId = "a1", receiverId = "b2", item = "the motor driver",
        dueIso = "2026-12-21T09:00+05:30", createdAt = 1766300000000, sourceText = "I'll bring the \"motor\" driver\n",
    )

    @Test fun sortedKeysNoWhitespaceAbsentOptionalsOmitted() {
        assertEquals(
            "{\"createdAt\":1766300000000,\"dueIso\":\"2026-12-21T09:00+05:30\",\"id\":\"0123\",\"item\":\"the motor driver\"," +
                "\"ownerId\":\"a1\",\"receiverId\":\"b2\",\"sourceText\":\"I'll bring the \\\"motor\\\" driver\\n\"}",
            Canonical.json(deal),
        )
        assertEquals(false, Canonical.json(deal.copy(dueIso = null)).contains("dueIso"))
        assertEquals(true, Canonical.json(deal.copy(photoSha256 = "ff")).contains("\"photoSha256\":\"ff\",\"receiverId\""))
    }

    @Test fun escapesControlAndNonAsciiConsistently() {
        assertEquals("\"a\\\\b\\u0001\\t\"", Canonical.escape("a\\b\u0001\t").let { "\"$it\"" })
        assertEquals("\"कल\"", "\"${Canonical.escape("कल")}\"")
    }

    @Test fun doneBytesAppendDone() {
        assertEquals(Canonical.json(deal) + "DONE", String(Canonical.doneBytes(deal), Charsets.UTF_8))
    }
}
