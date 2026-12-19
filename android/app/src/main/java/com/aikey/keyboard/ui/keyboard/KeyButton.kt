package com.aikey.keyboard.ui.keyboard

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.util.TypedValue
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.widget.TextView

data class KeyboardPalette(
    val background: Int,
    val toolbarBackground: Int,
    val toolbarText: Int,
    val keyNormal: Int,
    val keyNormalPressed: Int,
    val keyFunctional: Int,
    val keyFunctionalPressed: Int,
    val keyAccent: Int,
    val keyAccentPressed: Int,
    val keyText: Int,
    val keyAccentText: Int,
    val keyBorder: Int
) {
    companion object {
        val Light = KeyboardPalette(
            background = Color.parseColor("#ECEFF4"),
            toolbarBackground = Color.parseColor("#E2E6EE"),
            toolbarText = Color.parseColor("#2E3440"),
            keyNormal = Color.parseColor("#FFFFFF"),
            keyNormalPressed = Color.parseColor("#D8DEE9"),
            keyFunctional = Color.parseColor("#D4D9E2"),
            keyFunctionalPressed = Color.parseColor("#BCC4D2"),
            keyAccent = Color.parseColor("#2563EB"),
            keyAccentPressed = Color.parseColor("#1D4ED8"),
            keyText = Color.parseColor("#111827"),
            keyAccentText = Color.parseColor("#FFFFFF"),
            keyBorder = Color.parseColor("#CBD5E1")
        )

        val Dark = KeyboardPalette(
            background = Color.parseColor("#13161C"),
            toolbarBackground = Color.parseColor("#1B1F28"),
            toolbarText = Color.parseColor("#E5E7EB"),
            keyNormal = Color.parseColor("#2A2F3A"),
            keyNormalPressed = Color.parseColor("#3E4554"),
            keyFunctional = Color.parseColor("#1F242D"),
            keyFunctionalPressed = Color.parseColor("#323946"),
            keyAccent = Color.parseColor("#3B82F6"),
            keyAccentPressed = Color.parseColor("#2563EB"),
            keyText = Color.parseColor("#F9FAFB"),
            keyAccentText = Color.parseColor("#FFFFFF"),
            keyBorder = Color.parseColor("#374151")
        )
    }
}

@SuppressLint("ViewConstructor")
class KeyButton(
    context: Context,
    private val keySpec: KeySpec,
    private val isAccent: Boolean = false
) : TextView(context) {

    private var normalColor: Int = Color.WHITE
    private var pressedColor: Int = Color.LTGRAY
    private val cornerRadiusPx = dpToPx(8f)
    private val bgDrawable = GradientDrawable().apply {
        cornerRadius = cornerRadiusPx
    }

    private val repeatHandler = Handler(Looper.getMainLooper())
    private var isRepeating = false
    private var onKeyTriggered: ((KeySpec) -> Unit)? = null
    private var onLongPressTriggered: ((KeySpec) -> Boolean)? = null
    var hapticEnabled: Boolean = true

    private val repeatRunnable = object : Runnable {
        override fun run() {
            if (!isRepeating) return
            onKeyTriggered?.invoke(keySpec)
            repeatHandler.postDelayed(this, REPEAT_INTERVAL_MS)
        }
    }

    private val longPressRunnable = Runnable {
        if (onLongPressTriggered?.invoke(keySpec) == true) {
            isRepeating = false
            setPressedState(false)
        }
    }

    init {
        gravity = Gravity.CENTER
        isAllCaps = false
        includeFontPadding = false
        typeface = if (keySpec.isFunctional) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
        setTextSize(TypedValue.COMPLEX_UNIT_SP, if (keySpec.isFunctional) 14f else 19f)
        background = bgDrawable
        isClickable = true
        isFocusable = false
    }

    fun applyPalette(palette: KeyboardPalette, isShiftActive: Boolean = false) {
        when {
            isAccent -> {
                normalColor = palette.keyAccent
                pressedColor = palette.keyAccentPressed
                setTextColor(palette.keyAccentText)
            }
            isShiftActive -> {
                normalColor = palette.keyAccent
                pressedColor = palette.keyAccentPressed
                setTextColor(palette.keyAccentText)
            }
            keySpec.isFunctional -> {
                normalColor = palette.keyFunctional
                pressedColor = palette.keyFunctionalPressed
                setTextColor(palette.keyText)
            }
            else -> {
                normalColor = palette.keyNormal
                pressedColor = palette.keyNormalPressed
                setTextColor(palette.keyText)
            }
        }
        bgDrawable.setColor(normalColor)
        bgDrawable.setStroke(dpToPx(0.75f).toInt().coerceAtLeast(1), palette.keyBorder)
    }

    fun setListeners(
        onTrigger: (KeySpec) -> Unit,
        onLongPress: ((KeySpec) -> Boolean)? = null
    ) {
        this.onKeyTriggered = onTrigger
        this.onLongPressTriggered = onLongPress
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                setPressedState(true)
                if (hapticEnabled) {
                    performHapticFeedback(
                        HapticFeedbackConstants.KEYBOARD_TAP,
                        HapticFeedbackConstants.FLAG_IGNORE_VIEW_SETTING
                    )
                }
                if (keySpec is KeySpec.Backspace) {
                    onKeyTriggered?.invoke(keySpec)
                    isRepeating = true
                    repeatHandler.postDelayed(repeatRunnable, REPEAT_INITIAL_DELAY_MS)
                } else if (onLongPressTriggered != null) {
                    repeatHandler.postDelayed(longPressRunnable, LONG_PRESS_DELAY_MS)
                }
                return true
            }

            MotionEvent.ACTION_UP -> {
                val wasRepeating = isRepeating
                cancelPendingCallbacks()
                setPressedState(false)
                if (keySpec !is KeySpec.Backspace && !wasRepeating) {
                    if (event.x >= 0 && event.x <= width && event.y >= 0 && event.y <= height) {
                        onKeyTriggered?.invoke(keySpec)
                    }
                }
                return true
            }

            MotionEvent.ACTION_CANCEL -> {
                cancelPendingCallbacks()
                setPressedState(false)
                return true
            }
        }
        return super.onTouchEvent(event)
    }

    fun cancelPendingCallbacks() {
        isRepeating = false
        repeatHandler.removeCallbacks(repeatRunnable)
        repeatHandler.removeCallbacks(longPressRunnable)
    }

    private fun setPressedState(pressed: Boolean) {
        bgDrawable.setColor(if (pressed) pressedColor else normalColor)
    }

    private fun dpToPx(dp: Float): Float =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, dp, resources.displayMetrics)

    companion object {
        private const val REPEAT_INITIAL_DELAY_MS = 380L
        private const val REPEAT_INTERVAL_MS = 55L
        private const val LONG_PRESS_DELAY_MS = 450L
    }
}
