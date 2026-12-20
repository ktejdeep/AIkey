package com.aikey.keyboard

import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import android.widget.GridView
import android.widget.TextView
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.aikey.keyboard.ime.EditorInfoHelper
import com.aikey.keyboard.typing.LocalTyping
import com.aikey.keyboard.typing.WordSuggestion
import com.aikey.keyboard.ui.keyboard.AikeyKeyboardView
import com.aikey.keyboard.ui.keyboard.CommandToolbarState
import com.aikey.keyboard.ui.keyboard.ShiftState
import java.lang.reflect.Proxy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class KeyboardViewTest {
    @Test
    fun composingAndEmojiEdits() = InstrumentationRegistry.getInstrumentation().runOnMainSync {
        val field = EditText(InstrumentationRegistry.getInstrumentation().targetContext)
        val info = EditorInfo()
        val connection = checkNotNull(field.onCreateInputConnection(info))
        val config = EditorInfoHelper.inspect(info)
        val typing = LocalTyping()
        fun acceptFirst() {
            val choice = typing.suggestions(config, connection.getTextBeforeCursor(512, 0)).first()
            assertTrue(typing.accept(connection, config, field.selectionStart, choice, ShiftState.OFF))
        }
        "hel".forEach { typing.type(connection, config, it.toString()) }
        acceptFirst()
        typing.type(connection, config, ",")
        typing.type(connection, config, " ")
        "wor".forEach { typing.type(connection, config, it.toString()) }
        acceptFirst()
        assertEquals("Hello, world", field.text.toString())
        connection.setComposingRegion(7, 12)
        typing.insertEmoji(connection, "❤️")
        assertEquals("Hello, world❤️", field.text.toString())
        assertTrue(typing.deletePrevious(connection, config))
        assertEquals("Hello, world", field.text.toString())
        field.setSelection(7, 12)
        typing.insertEmoji(connection, "🍕")
        assertEquals("Hello, 🍕", field.text.toString())
        assertTrue(typing.deletePrevious(connection, config))
        assertEquals("Hello, ", field.text.toString())
    }

    private fun visible(root: View): List<View> = buildList {
        if (root.visibility != View.VISIBLE) return@buildList
        add(root)
        if (root is ViewGroup) {
            for (i in 0 until root.childCount) addAll(visible(root.getChildAt(i)))
        }
    }

    @Test
    fun wordStripAndEmojiRoundTrip() = InstrumentationRegistry.getInstrumentation().runOnMainSync {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val actions = mutableListOf<String>()
        val listener = AikeyKeyboardView.Listener::class.java
        val callbacks = Proxy.newProxyInstance(listener.classLoader, arrayOf(listener)) { _, method, args ->
            when (method.name) {
                "onWordSuggestionClicked" -> actions.add((args[0] as WordSuggestion).word)
                "onEmojiClicked", "onCharacterKey" -> actions.add(args[0] as String)
                else -> error("Unexpected action ${method.name}")
            }
        } as AikeyKeyboardView.Listener
        val keyboard = AikeyKeyboardView(context, callbacks)
        val width = (360 * context.resources.displayMetrics.density).toInt()
        fun layout() {
            keyboard.measure(
                View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED)
            )
            keyboard.layout(0, 0, width, keyboard.measuredHeight)
        }
        fun tap(label: String) {
            layout()
            val button = visible(keyboard).filterIsInstance<TextView>().first {
                it.isClickable && it.text.toString() == label
            }
            assertTrue(button.performClick())
        }
        keyboard.updateState(
            shiftState = ShiftState.OFF,
            toolbarState = CommandToolbarState.Words(listOf(WordSuggestion("Hello", 3)))
        )
        tap("Hello")
        val height = keyboard.height
        tap("?123")
        tap("😊")
        tap("Search")
        assertEquals(height, keyboard.height)
        "pizza".forEach { tap(it.toString()) }
        layout()
        val results = visible(keyboard).filterIsInstance<GridView>().single()
        assertEquals(1, results.count)
        assertTrue(results.performItemClick(results.getChildAt(0), 0, 0))
        tap("← ?123")
        tap("1")
        tap("ABC")
        tap("😊")
        tap("← ABC")
        tap("a")
        assertEquals(listOf("Hello", "🍕", "1", "a"), actions)
        assertEquals(height, keyboard.height)
    }
}
