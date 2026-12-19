package com.kairos.handshake.extract

import org.junit.Assert.assertEquals
import org.junit.Test

class PromiseRulesTest {
    private fun decision(s: String) = PromiseRules.check(s).decision

    @Test fun englishPromisesAreAccepted() {
        listOf(
            "I'll bring the motor driver tomorrow",
            "I will send you the notes tonight",
            "I'm going to finish the slides by Friday",
            "I am going to fix the code",
            "Let me get you the charger",
            "I can do the report",
            "I\u2019ll get the soldering iron",
        ).forEach { assertEquals(it, RuleDecision.PROMISE, decision(it)) }
    }

    @Test fun hinglishPromisesAreAccepted() {
        listOf(
            "kal la dunga", "main notes bhej dunga", "report kar dunga", "charger de dunga",
            "main kal le aaunga", "slides karungi", "file bhejdunga", "kar deta hoon",
        ).forEach { assertEquals(it, RuleDecision.PROMISE, decision(it)) }
    }

    @Test fun softPhrasesAreRejectedEvenWithAPromiseWord() {
        listOf(
            "dekhta hoon", "kal dekhte hain", "try karunga", "maybe I'll bring it", "I'll try to bring it",
            "I might send it", "let's see", "shayad kal la dunga", "let me think about it",
        ).forEach { assertEquals(it, RuleDecision.REJECTED, decision(it)) }
    }

    @Test fun ordinarySentencesAreNotPromises() {
        listOf("the motor driver is on the table", "did you eat", "will you come", "", "illness is bad")
            .forEach { assertEquals(it, RuleDecision.NONE, decision(it)) }
    }

    @Test fun longestPhraseWins() {
        assertEquals("i'll bring", PromiseRules.check("I'll bring it").phrase)
        assertEquals("la dunga", PromiseRules.check("kal la dunga").phrase)
    }
}
