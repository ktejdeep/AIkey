package com.aikey.keyboard.ui.keyboard

enum class KeyboardMode {
    QWERTY,
    QWERTY_EMAIL,
    QWERTY_URI,
    SYMBOLS,
    SYMBOLS_MORE,
    NUMBER_PAD,
    PHONE_PAD;

    val isAlphabetic: Boolean
        get() = this == QWERTY || this == QWERTY_EMAIL || this == QWERTY_URI
}

enum class ShiftState {
    OFF,
    ON,
    CAPS_LOCK
}

class ShiftStateMachine(private val doubleTapWindowMs: Long = 350L) {
    private var lastShiftTapTimeMs: Long = -1L

    fun onShiftTapped(current: ShiftState, nowMs: Long): ShiftState {
        val isDoubleTap = lastShiftTapTimeMs >= 0L && (nowMs - lastShiftTapTimeMs) <= doubleTapWindowMs
        lastShiftTapTimeMs = nowMs

        return when (current) {
            ShiftState.OFF -> ShiftState.ON
            ShiftState.ON -> if (isDoubleTap) ShiftState.CAPS_LOCK else ShiftState.OFF
            ShiftState.CAPS_LOCK -> ShiftState.OFF
        }
    }

    fun onCharacterCommitted(current: ShiftState): ShiftState =
        if (current == ShiftState.ON) ShiftState.OFF else current

    fun resetTapHistory() {
        lastShiftTapTimeMs = -1L
    }
}

sealed interface KeySpec {
    val weight: Float
    val isFunctional: Boolean

    data class Character(
        val primary: String,
        val shifted: String = primary.uppercase(),
        override val weight: Float = 1f
    ) : KeySpec {
        override val isFunctional: Boolean = false
        fun resolveLabel(shiftState: ShiftState): String =
            if (shiftState == ShiftState.OFF) primary else shifted
    }

    data class Shift(override val weight: Float = 1.5f) : KeySpec {
        override val isFunctional: Boolean = true
    }

    data class Backspace(override val weight: Float = 1.5f) : KeySpec {
        override val isFunctional: Boolean = true
    }

    data class ModeSwitch(
        val targetMode: KeyboardMode,
        val label: String,
        override val weight: Float = 1.4f
    ) : KeySpec {
        override val isFunctional: Boolean = true
    }

    data class SwitchIme(override val weight: Float = 1.1f) : KeySpec {
        override val isFunctional: Boolean = true
    }

    data class Space(override val weight: Float = 4.5f) : KeySpec {
        override val isFunctional: Boolean = false
    }

    data class Enter(override val weight: Float = 1.8f) : KeySpec {
        override val isFunctional: Boolean = true
    }
}

object KeyboardLayouts {

    private fun charRow(vararg chars: String, weight: Float = 1f): List<KeySpec> =
        chars.map { KeySpec.Character(primary = it, weight = weight) }

    private val alphaTopRow = charRow("q", "w", "e", "r", "t", "y", "u", "i", "o", "p")
    private val alphaMidRow = charRow("a", "s", "d", "f", "g", "h", "j", "k", "l")
    private val alphaThirdRow = buildList {
        add(KeySpec.Shift(weight = 1.5f))
        addAll(charRow("z", "x", "c", "v", "b", "n", "m"))
        add(KeySpec.Backspace(weight = 1.5f))
    }

    val qwertyRows: List<List<KeySpec>> = listOf(
        alphaTopRow,
        alphaMidRow,
        alphaThirdRow,
        listOf(
            KeySpec.ModeSwitch(KeyboardMode.SYMBOLS, "?123", weight = 1.4f),
            KeySpec.Character(",", ",", weight = 1f),
            KeySpec.SwitchIme(weight = 1.1f),
            KeySpec.Space(weight = 4.2f),
            KeySpec.Character(".", ".", weight = 1f),
            KeySpec.Enter(weight = 1.8f)
        )
    )

    val emailRows: List<List<KeySpec>> = listOf(
        alphaTopRow,
        alphaMidRow,
        alphaThirdRow,
        listOf(
            KeySpec.ModeSwitch(KeyboardMode.SYMBOLS, "?123", weight = 1.4f),
            KeySpec.Character("@", "@", weight = 1.1f),
            KeySpec.SwitchIme(weight = 1.0f),
            KeySpec.Space(weight = 3.2f),
            KeySpec.Character(".", ".", weight = 0.9f),
            KeySpec.Character(".com", ".com", weight = 1.2f),
            KeySpec.Enter(weight = 1.7f)
        )
    )

    val uriRows: List<List<KeySpec>> = listOf(
        alphaTopRow,
        alphaMidRow,
        alphaThirdRow,
        listOf(
            KeySpec.ModeSwitch(KeyboardMode.SYMBOLS, "?123", weight = 1.4f),
            KeySpec.Character("/", "/", weight = 1.1f),
            KeySpec.SwitchIme(weight = 1.0f),
            KeySpec.Space(weight = 3.2f),
            KeySpec.Character(".", ".", weight = 0.9f),
            KeySpec.Character(".com", ".com", weight = 1.2f),
            KeySpec.Enter(weight = 1.7f)
        )
    )

    val symbolRows: List<List<KeySpec>> = listOf(
        charRow("1", "2", "3", "4", "5", "6", "7", "8", "9", "0"),
        charRow("@", "#", "$", "_", "&", "-", "+", "(", ")", "/"),
        buildList {
            add(KeySpec.ModeSwitch(KeyboardMode.SYMBOLS_MORE, "=\\<", weight = 1.5f))
            addAll(charRow("*", "\"", "'", ":", ";", "!", "?"))
            add(KeySpec.Backspace(weight = 1.5f))
        },
        listOf(
            KeySpec.ModeSwitch(KeyboardMode.QWERTY, "ABC", weight = 1.4f),
            KeySpec.Character(",", ",", weight = 1f),
            KeySpec.SwitchIme(weight = 1.1f),
            KeySpec.Space(weight = 4.2f),
            KeySpec.Character(".", ".", weight = 1f),
            KeySpec.Enter(weight = 1.8f)
        )
    )

    val symbolMoreRows: List<List<KeySpec>> = listOf(
        charRow("~", "`", "|", "•", "√", "π", "÷", "×", "§", "Δ"),
        charRow("£", "¢", "€", "¥", "^", "°", "=", "{", "}", "\\"),
        buildList {
            add(KeySpec.ModeSwitch(KeyboardMode.SYMBOLS, "?123", weight = 1.5f))
            addAll(charRow("%", "©", "®", "™", "✓", "[", "]"))
            add(KeySpec.Backspace(weight = 1.5f))
        },
        listOf(
            KeySpec.ModeSwitch(KeyboardMode.QWERTY, "ABC", weight = 1.4f),
            KeySpec.Character("<", "<", weight = 1f),
            KeySpec.SwitchIme(weight = 1.1f),
            KeySpec.Space(weight = 4.2f),
            KeySpec.Character(">", ">", weight = 1f),
            KeySpec.Enter(weight = 1.8f)
        )
    )

    val numberPadRows: List<List<KeySpec>> = listOf(
        charRow("1", "2", "3"),
        charRow("4", "5", "6"),
        charRow("7", "8", "9"),
        listOf(
            KeySpec.Character("-", "-", weight = 0.8f),
            KeySpec.Character("0", "0", weight = 1.2f),
            KeySpec.Character(".", ".", weight = 0.8f),
            KeySpec.Backspace(weight = 1.2f)
        ),
        listOf(
            KeySpec.ModeSwitch(KeyboardMode.QWERTY, "ABC", weight = 1.2f),
            KeySpec.SwitchIme(weight = 1f),
            KeySpec.Character(",", ",", weight = 0.8f),
            KeySpec.Enter(weight = 1.6f)
        )
    )

    val phonePadRows: List<List<KeySpec>> = listOf(
        charRow("1", "2", "3"),
        charRow("4", "5", "6"),
        charRow("7", "8", "9"),
        listOf(
            KeySpec.Character("*", "*", weight = 1f),
            KeySpec.Character("0", "0", weight = 1f),
            KeySpec.Character("#", "#", weight = 1f)
        ),
        listOf(
            KeySpec.Character("+", "+", weight = 1f),
            KeySpec.SwitchIme(weight = 1f),
            KeySpec.Backspace(weight = 1f),
            KeySpec.Enter(weight = 1.5f)
        )
    )

    fun rowsFor(mode: KeyboardMode): List<List<KeySpec>> = when (mode) {
        KeyboardMode.QWERTY -> qwertyRows
        KeyboardMode.QWERTY_EMAIL -> emailRows
        KeyboardMode.QWERTY_URI -> uriRows
        KeyboardMode.SYMBOLS -> symbolRows
        KeyboardMode.SYMBOLS_MORE -> symbolMoreRows
        KeyboardMode.NUMBER_PAD -> numberPadRows
        KeyboardMode.PHONE_PAD -> phonePadRows
    }
}
