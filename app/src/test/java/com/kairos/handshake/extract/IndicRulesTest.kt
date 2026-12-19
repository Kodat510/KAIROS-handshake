package com.kairos.handshake.extract

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime

/** Pins the current Hindi, Tamil and Kannada lists. The lists themselves still need a native speaker. */
class IndicRulesTest {
    private val now = ZonedDateTime.of(2026, 12, 20, 10, 0, 0, 0, ZoneId.of("Asia/Kolkata"))
    private val extractor = Extractor(llm = null, now = { now })

    private fun decision(s: String, lang: Lang) = PromiseRules.check(s, lang).decision
    private fun fields(s: String, lang: Lang) = runBlocking { extractor.extract(s, listOf("Priya"), lang).fields }

    @Test fun hindiDevanagari() {
        assertEquals(RuleDecision.PROMISE, decision("मैं कल मोटर ड्राइवर ला दूंगा", Lang.HINDI))
        assertEquals(RuleDecision.PROMISE, decision("शाम को नोट्स भेजूँगी", Lang.HINDI))
        assertEquals(RuleDecision.REJECTED, decision("मैं देखता हूं", Lang.HINDI))
        assertEquals(RuleDecision.REJECTED, decision("शायद कल ला दूंगा", Lang.HINDI))
        val f = fields("मैं कल मोटर ड्राइवर ला दूंगा", Lang.HINDI)!!
        assertEquals("मोटर ड्राइवर", f.item)
        assertEquals(now.toLocalDate().plusDays(1), f.due!!.at.toLocalDate())
    }

    @Test fun hinglishStillWorksWhenHindiIsChosen() {
        assertEquals(RuleDecision.PROMISE, decision("kal la dunga", Lang.HINDI))
        assertEquals(RuleDecision.REJECTED, decision("dekhta hoon", Lang.HINDI))
    }

    @Test fun tamilScript() {
        assertEquals(RuleDecision.PROMISE, decision("நான் நாளை மோட்டார் டிரைவர் கொண்டு வருவேன்", Lang.TAMIL))
        assertEquals(RuleDecision.PROMISE, decision("நோட்ஸ் அனுப்புறேன்", Lang.TAMIL))
        assertEquals(RuleDecision.REJECTED, decision("நான் பார்க்கிறேன்", Lang.TAMIL))
        assertEquals(RuleDecision.NONE, decision("நான் சாப்பிட்டேன்", Lang.TAMIL))
        val f = fields("நான் நாளை மோட்டார் டிரைவர் கொண்டு வருவேன்", Lang.TAMIL)!!
        assertEquals("மோட்டார் டிரைவர்", f.item)
        assertEquals(now.toLocalDate().plusDays(1), f.due!!.at.toLocalDate())
    }

    @Test fun tanglish() {
        assertEquals(RuleDecision.PROMISE, decision("naalai charger tharen", Lang.TAMIL))
        assertEquals(RuleDecision.PROMISE, decision("saayangaalam notes anuppuven", Lang.TAMIL))
        assertEquals(RuleDecision.REJECTED, decision("try panren", Lang.TAMIL))
        assertEquals(RuleDecision.REJECTED, decision("paakalam", Lang.TAMIL))
        val f = fields("naan naalai saayangaalam charger kondu varen", Lang.TAMIL)!!
        assertEquals("charger", f.item)
        assertEquals(18, f.due!!.at.hour)
        assertEquals(now.toLocalDate().plusDays(1), f.due!!.at.toLocalDate())
    }

    @Test fun kannadaScript() {
        assertEquals(RuleDecision.PROMISE, decision("ನಾನು ನಾಳೆ ಮೋಟಾರ್ ಡ್ರೈವರ್ ತರುತ್ತೇನೆ", Lang.KANNADA))
        assertEquals(RuleDecision.PROMISE, decision("ಸಂಜೆ ನೋಟ್ಸ್ ಕಳಿಸ್ತೀನಿ", Lang.KANNADA))
        assertEquals(RuleDecision.REJECTED, decision("ನೋಡ್ತೀನಿ", Lang.KANNADA))
        assertEquals(RuleDecision.REJECTED, decision("ಬಹುಶಃ ನಾಳೆ ತರುತ್ತೇನೆ", Lang.KANNADA))
        val f = fields("ನಾನು ನಾಳೆ ಮೋಟಾರ್ ಡ್ರೈವರ್ ತರುತ್ತೇನೆ", Lang.KANNADA)!!
        assertEquals("ಮೋಟಾರ್ ಡ್ರೈವರ್", f.item)
        assertEquals(now.toLocalDate().plusDays(1), f.due!!.at.toLocalDate())
    }

    @Test fun kanglish() {
        assertEquals(RuleDecision.PROMISE, decision("naale charger kodtini", Lang.KANNADA))
        assertEquals(RuleDecision.REJECTED, decision("nodona", Lang.KANNADA))
        assertEquals(RuleDecision.REJECTED, decision("try maadtini", Lang.KANNADA))
        val f = fields("naanu naadiddu beligge book tartini", Lang.KANNADA)!!
        assertEquals("book", f.item)
        assertEquals(now.toLocalDate().plusDays(2), f.due!!.at.toLocalDate())
        assertEquals(9, f.due!!.at.hour)
    }

    @Test fun languageListsOnlyApplyForThatLanguage() {
        assertEquals(RuleDecision.NONE, decision("naale charger kodtini", Lang.ENGLISH))
        assertEquals(RuleDecision.PROMISE, decision("I'll bring it tomorrow", Lang.TAMIL))
    }

    @Test fun splitTomorrowFromEnglishAsr() {
        val f = runBlocking { extractor.extract("I'll bring the motor driver to morrow", emptyList()).fields }!!
        assertEquals("bring the motor driver", f.item)
        assertEquals(now.toLocalDate().plusDays(1), f.due!!.at.toLocalDate())
    }

    @Test fun noTimeWordMeansNoDate() {
        assertNull(fields("charger tharen", Lang.TAMIL)!!.due)
    }
}
