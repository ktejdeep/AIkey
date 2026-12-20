package com.aikey.keyboard.ui.keyboard

import android.text.InputType
import android.view.inputmethod.EditorInfo
import com.aikey.keyboard.ime.EditorInfoHelper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class KeyboardLayoutTest {

    @Test
    fun `qwerty layout has 4 rows and expected essential keys`() {
        val rows = KeyboardLayouts.rowsFor(KeyboardMode.QWERTY)
        assertEquals(4, rows.size)

        val flat = rows.flatten()
        assertTrue(flat.any { it is KeySpec.Shift })
        assertTrue(flat.any { it is KeySpec.Backspace })
        assertTrue(flat.any { it is KeySpec.Space })
        assertTrue(flat.any { it is KeySpec.Enter })
        assertTrue(flat.any { it == KeySpec.Emoji })
    }

    @Test
    fun `email and uri layouts expose domain quick keys`() {
        val emailChars = KeyboardLayouts.rowsFor(KeyboardMode.QWERTY_EMAIL)
            .flatten()
            .filterIsInstance<KeySpec.Character>()
            .map { it.primary }
        assertTrue(emailChars.contains("@"))
        assertTrue(emailChars.contains(".com"))

        val uriChars = KeyboardLayouts.rowsFor(KeyboardMode.QWERTY_URI)
            .flatten()
            .filterIsInstance<KeySpec.Character>()
            .map { it.primary }
        assertTrue(uriChars.contains("/"))
        assertTrue(uriChars.contains(".com"))
    }

    @Test
    fun `symbol and number pad layouts contain expected punctuation and digits`() {
        val symbols = KeyboardLayouts.rowsFor(KeyboardMode.SYMBOLS)
            .flatten()
            .filterIsInstance<KeySpec.Character>()
            .map { it.primary }
        assertTrue(listOf("1", "0", "@", "#", "!", "?").all { it in symbols })

        val symbolsMore = KeyboardLayouts.rowsFor(KeyboardMode.SYMBOLS_MORE)
            .flatten()
            .filterIsInstance<KeySpec.Character>()
            .map { it.primary }
        assertTrue(listOf("€", "^", "=", "{", "}", "\\").all { it in symbolsMore })

        val numberPad = KeyboardLayouts.rowsFor(KeyboardMode.NUMBER_PAD)
            .flatten()
            .filterIsInstance<KeySpec.Character>()
            .map { it.primary }
        assertTrue(listOf("0", "9", "-", ".", ",").all { it in numberPad })

        val phonePad = KeyboardLayouts.rowsFor(KeyboardMode.PHONE_PAD)
            .flatten()
            .filterIsInstance<KeySpec.Character>()
            .map { it.primary }
        assertTrue(listOf("0", "9", "*", "#", "+").all { it in phonePad })
    }

    @Test
    fun `shift state machine supports single tap toggle and double tap caps lock`() {
        val sm = ShiftStateMachine(doubleTapWindowMs = 350L)

        // Single tap OFF -> ON
        var state = sm.onShiftTapped(ShiftState.OFF, nowMs = 1000L)
        assertEquals(ShiftState.ON, state)

        // Quick second tap -> CAPS_LOCK
        state = sm.onShiftTapped(state, nowMs = 1200L)
        assertEquals(ShiftState.CAPS_LOCK, state)

        // Typing a character keeps CAPS_LOCK
        state = sm.onCharacterCommitted(state)
        assertEquals(ShiftState.CAPS_LOCK, state)

        // Tap from CAPS_LOCK -> OFF
        state = sm.onShiftTapped(state, nowMs = 2000L)
        assertEquals(ShiftState.OFF, state)

        // Slow taps toggle OFF -> ON -> OFF
        state = sm.onShiftTapped(state, nowMs = 3000L)
        assertEquals(ShiftState.ON, state)
        state = sm.onShiftTapped(state, nowMs = 4000L)
        assertEquals(ShiftState.OFF, state)
    }

    @Test
    fun `double tap locks from automatic capitalization and typing ends the tap sequence`() {
        val shift = ShiftStateMachine()
        val first = shift.onShiftTapped(ShiftState.ON, 1000)
        assertEquals(ShiftState.OFF, first)
        assertEquals(ShiftState.CAPS_LOCK, shift.onShiftTapped(first, 1100))
        assertEquals(ShiftState.OFF, shift.onShiftTapped(ShiftState.CAPS_LOCK, 1200))
        assertEquals(ShiftState.ON, shift.onShiftTapped(ShiftState.OFF, 1300))
        assertEquals(ShiftState.OFF, shift.onCharacterCommitted(ShiftState.ON))
        assertEquals(ShiftState.ON, shift.onShiftTapped(ShiftState.OFF, 1400))
    }

    @Test
    fun `character key resolves lowercase and uppercase based on shift state`() {
        val key = KeySpec.Character("a")
        assertEquals("a", key.resolveLabel(ShiftState.OFF))
        assertEquals("A", key.resolveLabel(ShiftState.ON))
        assertEquals("A", key.resolveLabel(ShiftState.CAPS_LOCK))
    }

    @Test
    fun `editor info helper detects password fields as sensitive`() {
        val info = EditorInfo().apply {
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
        }
        val config = EditorInfoHelper.inspect(info)
        assertTrue(config.isSensitiveField)
        assertFalse(config.autoCapSentences)
        assertEquals(KeyboardMode.QWERTY, config.initialMode)
    }

    @Test
    fun `editor info helper adapts email, uri, number, phone, and multiline fields`() {
        val emailConfig = EditorInfoHelper.inspect(EditorInfo().apply {
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS
            imeOptions = EditorInfo.IME_ACTION_NEXT
        })
        assertEquals(KeyboardMode.QWERTY_EMAIL, emailConfig.initialMode)
        assertEquals("Next", emailConfig.enterLabel)
        assertTrue(emailConfig.shouldPerformImeAction)
        assertFalse(emailConfig.autoCapSentences)

        val uriConfig = EditorInfoHelper.inspect(EditorInfo().apply {
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI
            imeOptions = EditorInfo.IME_ACTION_GO
        })
        assertEquals(KeyboardMode.QWERTY_URI, uriConfig.initialMode)
        assertEquals("Go", uriConfig.enterLabel)
        assertTrue(uriConfig.shouldPerformImeAction)

        val numberConfig = EditorInfoHelper.inspect(EditorInfo().apply {
            inputType = InputType.TYPE_CLASS_NUMBER
            imeOptions = EditorInfo.IME_ACTION_DONE
        })
        assertEquals(KeyboardMode.NUMBER_PAD, numberConfig.initialMode)
        assertEquals("Done", numberConfig.enterLabel)

        val phoneConfig = EditorInfoHelper.inspect(EditorInfo().apply {
            inputType = InputType.TYPE_CLASS_PHONE
        })
        assertEquals(KeyboardMode.PHONE_PAD, phoneConfig.initialMode)

        val multilineConfig = EditorInfoHelper.inspect(EditorInfo().apply {
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE
            imeOptions = EditorInfo.IME_ACTION_SEND or EditorInfo.IME_FLAG_NO_ENTER_ACTION
        })
        assertTrue(multilineConfig.isMultiLine)
        assertFalse(multilineConfig.shouldPerformImeAction)
        assertEquals("↵", multilineConfig.enterLabel)
    }
}
