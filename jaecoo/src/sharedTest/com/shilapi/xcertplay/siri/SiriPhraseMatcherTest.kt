package com.shilapi.xcertplay.siri

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SiriPhraseMatcherTest {
    @Test fun grammarIncludesTargetsAndUnk() {
        val g = SiriPhraseMatcher.GRAMMAR_JSON
        assertTrue(g.contains("\"привет сири\""))
        assertTrue(g.contains("\"hey siri\""))
        assertTrue(g.contains("\"сири\""))
        assertTrue(g.contains("\"[unk]\""))
    }

    @Test fun matchesRussianWake() {
        assertTrue(SiriPhraseMatcher.matches("привет сири"))
        assertTrue(SiriPhraseMatcher.matches("Привет, Сири!"))
        assertTrue(SiriPhraseMatcher.matches("сири"))
    }

    @Test fun matchesEnglishWake() {
        assertTrue(SiriPhraseMatcher.matches("hey siri"))
        assertTrue(SiriPhraseMatcher.matches("Hey Siri"))
    }

    @Test fun rejectsUnkAndEmpty() {
        assertFalse(SiriPhraseMatcher.matches(""))
        assertFalse(SiriPhraseMatcher.matches("[unk]"))
        assertFalse(SiriPhraseMatcher.matches("unk"))
        assertFalse(SiriPhraseMatcher.matches("привет"))
    }

    @Test fun extractHeardPrefersFinalText() {
        assertEquals(
            "привет сири",
            SiriPhraseMatcher.extractHeard("""{"text" : "привет сири"}"""),
        )
        assertEquals(
            "hey siri",
            SiriPhraseMatcher.extractHeard("""{"partial" : "hey siri"}"""),
        )
    }

    @Test fun normalizeCollapsesNoise() {
        assertEquals("привет сири", SiriPhraseMatcher.normalize("  Привет,   Сири!! "))
    }
}
