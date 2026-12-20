package com.aikey.keyboard.typing

import android.text.InputType
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputConnection
import com.aikey.keyboard.ime.EditorInfoHelper
import com.aikey.keyboard.ui.keyboard.ShiftState
import java.lang.reflect.Proxy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LocalTypingTest {
    // Exercise the actual InputConnection calls, including offsets and batch boundaries.
    private class Editor(initial: String = "", val supportsRegions: Boolean = true) {
        var before = initial
        var after = ""
        var selected = ""
        var reads = 0
        var batches = 0
        var regions = 0
        var composing = -1
        val connection = Proxy.newProxyInstance(
            InputConnection::class.java.classLoader, arrayOf(InputConnection::class.java)
        ) { _, method, args ->
            when (method.name) {
                "getSelectedText" -> { reads++; selected }
                "getTextBeforeCursor" -> { reads++; before.takeLast(args[0] as Int) }
                "getTextAfterCursor" -> { reads++; after.take(args[0] as Int) }
                "beginBatchEdit" -> { batches++; true }
                "endBatchEdit" -> { batches--; true }
                "finishComposingText" -> { composing = -1; true }
                "setComposingRegion" -> {
                    assertEquals(before.length, args[1])
                    if (supportsRegions) {
                        regions++
                        composing = args[0] as Int
                    }
                    supportsRegions
                }
                "deleteSurroundingText" -> {
                    assertEquals(0, args[1])
                    before = before.dropLast(args[0] as Int)
                    true
                }
                "deleteSurroundingTextInCodePoints" -> {
                    before = before.dropLast(args[0] as Int)
                    true
                }
                "commitText" -> {
                    assertEquals(1, args[1])
                    if (composing >= 0) before = before.take(composing)
                    composing = -1
                    selected = ""
                    before += args[0].toString()
                    true
                }
                else -> error("Unexpected editor call: ${method.name}")
            }
        } as InputConnection
    }

    private val typing = LocalTyping()
    private fun config(type: Int, options: Int = 0) = EditorInfoHelper.inspect(EditorInfo().apply {
        inputType = type
        imeOptions = options
    })
    private val plain = config(InputType.TYPE_CLASS_TEXT)
    private fun type(editor: Editor, text: String) = typing.type(editor.connection, plain, text)
    private fun accept(editor: Editor, index: Int = 0) {
        val choice = typing.suggestions(plain, editor.before)[index]
        assertTrue(typing.accept(editor.connection, plain, editor.before.length, choice, ShiftState.OFF))
        assertEquals(0, editor.batches)
        assertEquals(-1, editor.composing)
    }

    @Test
    fun `normal typing never requires acceptance and leaves text untouched`() {
        val editor = Editor()
        val text = "i am goin to get 2 apples. /calc 1+2"
        text.forEach {
            type(editor, it.toString())
            typing.suggestions(plain, editor.before)
        }
        assertEquals(text, editor.before)
        assertEquals(0, editor.regions)
        assertEquals(text.count { it in " ." }, editor.reads)
    }

    @Test
    fun `completion composes only the partial word and respects punctuation and manual spaces`() {
        val editor = Editor("hel")
        accept(editor)
        assertEquals(1, editor.regions)
        assertEquals("Hello", editor.before)
        type(editor, ",")
        type(editor, " ")
        type(editor, "wor")
        accept(editor)
        type(editor, "!")
        assertEquals("Hello, world!", editor.before)
        accept(editor)
        type(editor, " ")
        type(editor, "am")
        assertEquals("Hello, world! I am", editor.before)
    }

    @Test
    fun `next word chains and continued typing add exactly one separator`() {
        for (initial in listOf("I am going", "I am going ")) {
            val editor = Editor(initial)
            accept(editor)
            assertEquals("I am going to", editor.before)
            accept(editor)
            type(editor, "p")
            assertEquals("I am going to the p", editor.before)
        }
    }

    @Test
    fun `long documents and editors without composing region support preserve existing content`() {
        val editor = Editor("hel", supportsRegions = false)
        accept(editor)
        assertEquals("Hello", editor.before)
        val long = "hello ".repeat(150)
        val document = Editor(long + "hel")
        accept(document)
        assertEquals(long + "hello", document.before)
        assertEquals(0, document.regions)
    }

    @Test
    fun `moving the caret clears pending space and stale or mid-word taps do nothing`() {
        val editor = Editor("hel")
        val choice = typing.suggestions(plain, editor.before).first()
        fun reject() {
            val before = editor.before
            assertFalse(typing.accept(editor.connection, plain, before.length, choice, ShiftState.OFF))
            assertEquals(before, editor.before)
        }
        editor.selected = "text"
        reject()
        editor.selected = ""
        editor.after = "met"
        reject()
        editor.after = ""
        editor.before = "Good"
        reject()
        editor.before = "hel"
        accept(editor)
        typing.selectionChanged(0, 0)
        type(editor, "s")
        assertEquals("Hellos", editor.before)
    }

    @Test
    fun `suggestion taps cannot modify slash commands`() {
        val choice = WordSuggestion("hello", 3)
        for (command in listOf("/ai hel", "/ask hel", "/comment hel", "/calc hel", "/a")) {
            val editor = Editor(command)
            assertFalse(typing.accept(editor.connection, plain, command.length, choice, ShiftState.OFF))
            assertEquals(command, editor.before)
            assertEquals(0, editor.regions)
        }
    }

    @Test
    fun `offline fixes preserve case and punctuation and Backspace keeps a rejected spelling`() {
        for ((original, fixed) in mapOf("teh" to "the", "Teh" to "The", "TEH" to "THE",
            "freind" to "friend", "dont" to "don't", "definately" to "definitely",
            "messaeg" to "message", "tomorow" to "tomorrow")) {
            for (boundary in listOf(" ", ".", "!", ",", "\n")) {
                val editor = Editor("Say $original")
                type(editor, boundary)
                assertEquals("Say $fixed$boundary", editor.before)
                typing.selectionChanged(editor.before.length, editor.before.length)
                assertTrue(typing.deletePrevious(editor.connection, plain))
                assertEquals("Say $original", editor.before)
                typing.selectionChanged(editor.before.length, editor.before.length)
                type(editor, boundary)
                assertEquals("Say $original$boundary", editor.before)
                assertEquals(0, editor.batches)
                typing.reset()
            }
        }
    }

    @Test
    fun `undo expires on another key cursor change field reset or a changed suffix`() {
        val editor = Editor("teh")
        type(editor, " ")
        type(editor, "x")
        typing.deletePrevious(editor.connection, plain)
        assertEquals("the ", editor.before)
        for (action in listOf("move", "restart", "external")) {
            editor.before = "teh"
            type(editor, " ")
            when (action) {
                "move" -> typing.selectionChanged(0, 0)
                "restart" -> typing.reset()
                "external" -> editor.before = "new "
            }
            typing.deletePrevious(editor.connection, plain)
            assertEquals(if (action == "external") "new" else "the", editor.before)
        }
    }

    @Test
    fun `do not silently edit commands links names selections or partial tokens`() {
        for (text in listOf("/ai write teh", "/ask teh", "/comment teh", "/calc teh", "@teh", "a@teh",
            "https://teh", "#teh", "a_teh", "1teh", "TeH", "the", "we", "there", "Quincy")) {
            val editor = Editor(text)
            type(editor, " ")
            assertEquals("$text ", editor.before)
        }
        val editor = Editor("teh")
        editor.after = "ran"
        type(editor, " ")
        assertEquals("teh ", editor.before)
        editor.before = "teh"
        editor.after = ""
        editor.selected = " next"
        type(editor, " ")
        assertEquals("teh ", editor.before)
        val disabled = Editor("teh")
        typing.type(disabled.connection, plain, " ", autocorrect = false)
        assertEquals("teh ", disabled.before)
        assertEquals(0, disabled.reads)
    }

    @Test
    fun `sensitive fields bypass suggestions and stale taps without reading editor text`() {
        val text = InputType.TYPE_CLASS_TEXT
        val blocked = listOf(
            config(text or InputType.TYPE_TEXT_VARIATION_PASSWORD),
            config(text or InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD),
            config(text or InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD),
            config(InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_VARIATION_PASSWORD),
            config(text, EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING),
            EditorInfoHelper.inspect(null)
        )
        for (field in blocked) {
            val editor = Editor("hel")
            assertTrue(field.isSensitiveField)
            assertFalse(field.allowWordSuggestions)
            assertTrue(typing.suggestions(field, editor.before).isEmpty())
            assertFalse(typing.accept(editor.connection, field, 3, WordSuggestion("Hello", 3), ShiftState.OFF))
            typing.type(editor.connection, field, "p")
            assertEquals("help", editor.before)
            editor.before = "teh"
            typing.type(editor.connection, field, " ")
            assertEquals("teh ", editor.before)
            assertEquals(0, editor.reads)
        }
    }

    @Test
    fun `opted out and special text fields do not get predictions`() {
        for (variation in listOf(
            InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS, InputType.TYPE_TEXT_FLAG_AUTO_COMPLETE,
            InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS,
            InputType.TYPE_TEXT_VARIATION_WEB_EMAIL_ADDRESS, InputType.TYPE_TEXT_VARIATION_URI,
            InputType.TYPE_TEXT_VARIATION_FILTER
        )) assertFalse(config(InputType.TYPE_CLASS_TEXT or variation).allowWordSuggestions)
        assertFalse(config(InputType.TYPE_CLASS_NUMBER).allowWordSuggestions)
        assertFalse(config(InputType.TYPE_CLASS_PHONE).allowWordSuggestions)
        assertTrue(config(InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE).allowWordSuggestions)
    }

    @Test
    fun `emoji commits as one string without replacing the preceding word`() {
        val editor = Editor("hel")
        accept(editor)
        editor.composing = 0
        typing.insertEmoji(editor.connection, "❤️")
        assertEquals("Hello❤️", editor.before)
        assertTrue(typing.deletePrevious(editor.connection, plain))
        assertEquals("Hello", editor.before)
        typing.insertEmoji(editor.connection, "❤️")
        typing.insertEmoji(editor.connection, "😀")
        assertEquals("Hello❤️😀", editor.before)
        assertEquals(0, editor.batches)
    }
}
