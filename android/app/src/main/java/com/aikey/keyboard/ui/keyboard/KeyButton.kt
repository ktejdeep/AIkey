package com.aikey.keyboard.ui.keyboard

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Typeface
import android.util.TypedValue
import android.view.Gravity

@SuppressLint("ViewConstructor")
internal class KeyButton(
    context: Context,
    onTrigger: (KeySpec) -> Unit
) : GlassButton(context, key = true) {
    private lateinit var spec: KeySpec
    private var maxLabelSize = 0

    init {
        gravity = Gravity.CENTER
        isFocusable = false
        setOnClickListener { onTrigger(spec) }
    }

    fun bind(key: KeySpec, label: String, palette: KeyboardPalette, shiftActive: Boolean) {
        if (!::spec.isInitialized || spec != key) {
            spec = key
            typeface = if (key.isFunctional || key is KeySpec.Space) Typeface.create("sans-serif-medium", 0)
                else Typeface.DEFAULT
            letterSpacing = if (key is KeySpec.Space) 0.13f else 0f
            val size = when {
                key is KeySpec.Space -> 13
                key.isFunctional || label.length > 1 -> 14
                else -> 21
            }
            if (size != maxLabelSize) {
                maxLabelSize = size
                setAutoSizeTextTypeUniformWithConfiguration(9, size, 1, TypedValue.COMPLEX_UNIT_SP)
            }
        }
        if (text != label) text = label
        val tone = when {
            key is KeySpec.Enter || shiftActive -> palette.accent
            key is KeySpec.Space -> palette.space
            key.isFunctional -> palette.function
            else -> palette.letter
        }
        val icon = when (key) {
            is KeySpec.Shift -> if (label == "⇪") KeyIcon.LOCK else KeyIcon.SHIFT
            is KeySpec.Backspace -> KeyIcon.DELETE
            is KeySpec.Enter -> if (label == "↵") KeyIcon.RETURN else null
            KeySpec.Emoji -> KeyIcon.SMILE
            is KeySpec.SwitchIme -> KeyIcon.GLOBE
            else -> null
        }
        style(palette, tone, icon)
        if (key is KeySpec.Shift) isSelected = shiftActive
    }
}
