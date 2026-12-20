package com.aikey.keyboard.ui.keyboard

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EmojiPickerTest {
    @Test
    fun `every category is selectable and entries have unique glyphs and search labels`() {
        val picker = EmojiPicker()
        val categories = EmojiCatalog.categories
        assertEquals(
            listOf("Smileys", "People", "Animals", "Food", "Activities", "Travel", "Objects", "Symbols"),
            categories.map { it.name }
        )
        val glyphs = mutableSetOf<String>()
        categories.forEachIndexed { index, category ->
            picker.select(index)
            assertEquals(category.entries, picker.items)
            assertTrue(picker.items.size >= 30)
            for (emoji in picker.items) {
                assertTrue(emoji.glyph.isNotBlank() && emoji.keywords.isNotBlank())
                assertTrue(glyphs.add(emoji.glyph))
            }
        }
    }

    @Test
    fun `search works across categories and returns to the original tab`() {
        val picker = EmojiPicker()
        picker.select(2)
        picker.toggleSearch()
        "pizza".forEach(picker::type)
        assertEquals("🍕", picker.items.single().glyph)
        picker.erase()
        assertEquals("pizz", picker.query)
        picker.type('x')
        assertTrue(picker.items.isEmpty())
        picker.toggleSearch()
        assertFalse(picker.searching)
        assertEquals("", picker.query)
        assertEquals("🐶", picker.items.first().glyph)
    }

    @Test
    fun `search finds common aliases and closing clears input`() {
        for ((term, emoji) in mapOf("heart" to "❤️", "laugh" to "😂", "thumbsup" to "👍", "CAT" to "🐱")) {
            assertTrue(EmojiCatalog.search(term).any { it.glyph == emoji })
        }
        val picker = EmojiPicker()
        picker.toggleSearch()
        "heart".forEach(picker::type)
        picker.close()
        assertFalse(picker.searching)
        assertEquals("", picker.query)
        assertEquals(0, picker.category)
        picker.type('a')
        assertEquals("", picker.query)
    }

    @Test
    fun `alphabet and symbol pages each expose one emoji key with mode switch intact`() {
        for (mode in KeyboardMode.entries.filter { it.isAlphabetic || it == KeyboardMode.SYMBOLS ||
            it == KeyboardMode.SYMBOLS_MORE }) {
            val row = KeyboardLayouts.rowsFor(mode).last()
            assertEquals(1, row.count { it == KeySpec.Emoji })
            val switch = row.filterIsInstance<KeySpec.ModeSwitch>().single()
            assertEquals(if (mode.isAlphabetic) KeyboardMode.SYMBOLS else KeyboardMode.QWERTY, switch.targetMode)
            assertTrue(row.any { it is KeySpec.Space })
        }
    }
}
