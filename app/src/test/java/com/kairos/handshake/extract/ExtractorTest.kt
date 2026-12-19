package com.kairos.handshake.extract

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime

class ExtractorTest {
    private val now = ZonedDateTime.of(2026, 12, 16, 10, 0, 0, 0, ZoneId.of("Asia/Kolkata"))
    private val roster = listOf("Arun", "Priya")

    private class FakeLlm(private val answer: DealCall?) : LlmExtractor {
        var calls = 0
        override suspend fun createDeal(sentence: String, rosterNames: List<String>): DealCall? {
            calls++
            return answer
        }
        override fun close() = Unit
    }

    private fun extract(sentence: String, llm: FakeLlm) = runBlocking { Extractor(llm, { now }).extract(sentence, roster) }

    @Test fun validLlmCallIsUsed() {
        val llm = FakeLlm(DealCall("me", "the motor driver", "tomorrow"))
        val fields = extract("I'll bring the motor driver tomorrow", llm).fields!!
        assertEquals(FieldSource.LLM, fields.source)
        assertEquals("bring the motor driver", fields.item)
        assertEquals(17, fields.due!!.at.dayOfMonth)
    }

    @Test fun nonPromiseNeverReachesTheLlm() {
        val llm = FakeLlm(DealCall("me", "x", ""))
        val result = extract("maybe I'll bring it", llm)
        assertNull(result.fields)
        assertEquals(0, llm.calls)
    }

    @Test fun hallucinatedItemFallsBackToRules() {
        val fields = extract("I'll bring the motor driver tomorrow", FakeLlm(DealCall("me", "a pizza", "tomorrow"))).fields!!
        assertEquals(FieldSource.RULES, fields.source)
        assertEquals("bring the motor driver", fields.item)
        assertEquals("tomorrow", fields.duePhrase)
    }

    @Test fun noLlmCallFallsBackToRules() {
        val fields = extract("I will send you the notes tonight", FakeLlm(null)).fields!!
        assertEquals(FieldSource.RULES, fields.source)
        assertEquals("send the notes", fields.item)
        assertEquals(20, fields.due!!.at.hour)
    }

    @Test fun hinglishFallbackTakesTheObjectBeforeTheVerb() {
        val fields = extract("kal motor driver la dunga", FakeLlm(null)).fields!!
        assertEquals("motor driver", fields.item)
        assertEquals(17, fields.due!!.at.dayOfMonth)
    }

    @Test fun rosterNameIsNotPartOfTheItem() {
        val fields = extract("I'll send Priya the slides by Friday", FakeLlm(null)).fields!!
        assertEquals("send the slides", fields.item)
        assertEquals(18, fields.due!!.at.dayOfMonth)
    }

    @Test fun unknownOwnerBecomesMe() {
        val fields = extract("I'll bring the charger", FakeLlm(DealCall("Ravi", "the charger", ""))).fields!!
        assertEquals("me", fields.owner)
        assertNull(fields.due)
    }

    @Test fun llmDuePhraseNotInTheSentenceIsIgnored() {
        val fields = extract("I'll bring the charger tomorrow", FakeLlm(DealCall("me", "the charger", "next month"))).fields!!
        assertEquals("tomorrow", fields.duePhrase)
    }
}
