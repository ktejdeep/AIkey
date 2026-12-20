package com.aikey.keyboard.typing

import com.aikey.keyboard.ui.keyboard.ShiftState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WordPredictorTest {
    private fun labels(text: String) = WordPredictor.suggest(text).map { it.word }

    @Test
    fun `predict after a complete word with or without a trailing space`() {
        val expected = listOf("to", "home", "there")
        assertEquals(expected, labels("I am going"))
        assertEquals(expected, labels("I am going "))
        assertEquals(listOf("to", "there"), labels("I am going t").take(2))
        assertEquals("going", labels("I am go").first())
        assertEquals("morning", labels("Good ").first())
        assertEquals("soon", labels("See you").first())
        assertEquals("know", labels("please let me ").first())
    }

    @Test
    fun `capitalization follows sentence boundaries typed case and caps lock`() {
        assertEquals("Hello", labels("hel").first())
        assertEquals("Hello", labels("Ok! hel").first())
        assertEquals("Hello", labels("Ok.\nhel").first())
        assertEquals("hello", labels("Say hel").first())
        assertEquals("Hello", labels("Say Hel").first())
        assertEquals("HELLO", labels("Say HEL").first())
        assertEquals("HELLO", WordPredictor.suggest("Say hel").first().label(ShiftState.CAPS_LOCK))
        assertTrue(labels("Great! ").all { it.first().isUpperCase() })
        assertTrue(labels("").all { it.first().isUpperCase() })
    }

    @Test
    fun `partial words are replaced and predictions specify when to add a separator`() {
        assertEquals(WordSuggestion("Hello", 3), WordPredictor.suggest("hel").first())
        assertEquals(WordSuggestion("to", 0, true), WordPredictor.suggest("going").first())
        assertEquals(WordSuggestion("to", 0), WordPredictor.suggest("going ").first())
        assertEquals(WordSuggestion("I", 0, true), WordPredictor.suggest("Done!").first())
        assertEquals("don't", labels("I don'").first())
    }

    @Test
    fun `longer contexts outrank generic predictions with and without a separator`() {
        for (suffix in listOf("", " ")) {
            assertEquals("doing", labels("How are you$suffix").first())
            assertEquals("there", labels("I will be$suffix").first())
            assertEquals("now", labels("Where are you$suffix").first())
            assertEquals("seeing", labels("Looking forward to$suffix").first())
        }
        assertEquals("home", labels("On my way h").first())
        assertEquals("Hello", labels("He").first())
    }

    @Test
    fun `offer spelling fixes without making ambiguous edits automatically`() {
        assertEquals("the", labels("fix teh").first())
        assertEquals("World", labels("Wrold").first())
        assertTrue("keyboard" in labels("a keybord"))
        assertEquals(null, EnglishSpelling.correction("keybord"))
    }

    @Test
    fun `candidates stay bounded and never echo unknown typed material`() {
        for (input in listOf("I", "going", "hello ", "yo", "QW", "Hi. ", "It is a ", "abcdef".repeat(200))) {
            val words = labels(input)
            assertTrue(words.size <= 3)
            assertEquals(words.distinct(), words)
        }
        assertTrue(labels("unrecognizablexyz").isEmpty())
        assertTrue(labels("@hel").isEmpty())
        assertTrue(labels("a".repeat(512)).isEmpty())
    }
}
