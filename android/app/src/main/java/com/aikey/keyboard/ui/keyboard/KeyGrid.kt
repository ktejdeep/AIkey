package com.aikey.keyboard.ui.keyboard

import android.annotation.SuppressLint
import android.content.Context
import android.os.Build
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.ViewConfiguration
import android.view.ViewGroup

/** Uses the same bounds for layout and touch, including the gaps between key faces. */
@SuppressLint("ViewConstructor") // Created directly by the IME with its callbacks.
internal class KeyGrid(
    context: Context,
    private val onTrigger: (KeySpec) -> Unit,
    private val onSwitchIme: () -> Unit
) : ViewGroup(context), KeyPressHandler.Host {
    private val presses = KeyPressHandler(ViewConfiguration.get(context).scaledTouchSlop, this)
    private var cells = emptyList<KeyGeometry.Cell>()
    private var mode = KeyboardMode.QWERTY
    var hapticEnabled = true

    fun setMode(value: KeyboardMode) {
        presses.cancel()
        mode = value
        // Update hit testing now, even when a second tap arrives before the next layout.
        cells = KeyGeometry.cells(value, measuredWidth, measuredHeight)
        while (childCount > cells.size) removeViewAt(childCount - 1)
        while (childCount < cells.size) addView(KeyButton(context, onTrigger))
        requestLayout()
    }

    fun button(index: Int) = getChildAt(index) as KeyButton

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val w = MeasureSpec.getSize(widthMeasureSpec)
        val h = MeasureSpec.getSize(heightMeasureSpec)
        if (w != measuredWidth || h != measuredHeight) {
            presses.cancel()
            cells = KeyGeometry.cells(mode, w, h)
        }
        setMeasuredDimension(w, h)
        cells.forEachIndexed { i, cell ->
            getChildAt(i).measure(
                MeasureSpec.makeMeasureSpec(cell.right - cell.left, MeasureSpec.EXACTLY),
                MeasureSpec.makeMeasureSpec(cell.bottom - cell.top, MeasureSpec.EXACTLY)
            )
        }
    }

    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        cells.forEachIndexed { i, cell ->
            getChildAt(i).layout(cell.left, cell.top, cell.right, cell.bottom)
        }
    }

    override fun onInterceptTouchEvent(event: MotionEvent) = true

    @SuppressLint("ClickableViewAccessibility") // Child buttons also expose accessible clicks.
    override fun onTouchEvent(event: MotionEvent): Boolean {
        val i = event.actionIndex
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN -> {
                if (event.actionMasked == MotionEvent.ACTION_DOWN) presses.cancel()
                presses.down(event.getPointerId(i), event.getX(i), event.getY(i))
            }
            MotionEvent.ACTION_MOVE -> {
                val active = event.findPointerIndex(presses.pointerId)
                if (active >= 0) presses.move(presses.pointerId, event.getX(active), event.getY(active))
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_POINTER_UP -> {
                val id = event.getPointerId(i)
                if (Build.VERSION.SDK_INT >= 33 && event.flags and MotionEvent.FLAG_CANCELED != 0) {
                    if (id == presses.pointerId) presses.cancel()
                } else {
                    presses.up(id, event.getX(i), event.getY(i))
                }
            }
            MotionEvent.ACTION_CANCEL -> presses.cancel()
        }
        return true
    }

    override fun hitTest(x: Float, y: Float) = cells.indexOfFirst { it.contains(x, y) }
    override fun cell(index: Int) = cells[index]
    override fun highlight(index: Int, pressed: Boolean) {
        button(index).isPressed = pressed
        if (pressed && hapticEnabled) performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
    }

    override fun trigger(spec: KeySpec) = onTrigger(spec)
    override fun switchIme() = onSwitchIme()
    override fun schedule(task: Runnable, delayMs: Long) {
        postDelayed(task, delayMs)
    }
    override fun unschedule(task: Runnable) {
        removeCallbacks(task)
    }

    fun cancelTouches() = presses.cancel()

    override fun onDetachedFromWindow() {
        presses.cancel()
        super.onDetachedFromWindow()
    }
}
