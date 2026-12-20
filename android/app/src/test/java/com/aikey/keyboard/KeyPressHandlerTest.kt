package com.aikey.keyboard.ui.keyboard

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

internal class KeyPressHandlerTest : KeyPressHandler.Host {
    private var keys = KeyGeometry.cells(KeyboardMode.QWERTY, 360, 228)
    private val presses = KeyPressHandler(5, this)
    private val events = mutableListOf<String>()
    private var timer: Runnable? = null
    private var delay = 0L
    private var highlight = -1

    override fun hitTest(x: Float, y: Float) = keys.indexOfFirst { it.contains(x, y) }
    override fun cell(index: Int) = keys[index]
    override fun highlight(index: Int, pressed: Boolean) {
        assertEquals(if (pressed) -1 else index, highlight)
        highlight = if (pressed) index else -1
    }
    override fun trigger(spec: KeySpec) {
        events += when (spec) {
            is KeySpec.Character -> spec.primary
            is KeySpec.ModeSwitch -> {
                keys = KeyGeometry.cells(spec.targetMode, 360, 228)
                spec.label
            }
            is KeySpec.Space -> " "
            is KeySpec.Backspace -> "del"
            is KeySpec.Shift -> "shift"
            KeySpec.Emoji -> "emoji"
            else -> error("Unexpected key $spec")
        }
    }
    override fun switchIme() { events += "picker" }
    override fun schedule(task: Runnable, delayMs: Long) {
        assertNull(timer)
        timer = task
        delay = delayMs
    }
    override fun unschedule(task: Runnable) { if (task === timer) timer = null }

    private fun fireTimer(after: Long) {
        assertEquals(after, delay)
        val task = checkNotNull(timer)
        timer = null
        task.run()
    }

    @Test
    fun `emoji hits preserve the alphabet and symbol switch targets`() {
        fun tap(x: Float, y: Float) {
            presses.down(0, x, y)
            presses.up(0, x, y)
        }
        tap(96f, 200f)
        tap(16f, 200f)
        tap(96f, 200f)
        tap(16f, 20f)
        tap(16f, 200f)
        tap(16f, 20f)
        assertEquals(listOf("emoji", "?123", "emoji", "1", "ABC", "q"), events)
        assertEquals(-1, highlight)
    }

    @Test
    fun `rapid overlaps and same-key double taps commit once each in down order`() {
        repeat(50) {
            presses.down(0, 12f, 20f)
            presses.down(1, 54f, 20f)
            presses.up(1, 54f, 20f)
            presses.up(0, 12f, 20f)
            presses.down(1, 54f, 20f)
            presses.down(0, 54f, 20f)
            presses.up(1, 54f, 20f)
            presses.up(0, 54f, 20f)
        }
        assertEquals("qwww".repeat(50), events.joinToString(""))
        assertEquals(-1, highlight)
    }

    @Test
    fun `overlapping mode and shift taps resolve before the next key`() {
        presses.down(0, 10f, 130f)
        presses.down(1, 15f, 20f)
        presses.up(1, 15f, 20f)
        presses.up(0, 10f, 130f)
        presses.down(0, 10f, 200f)
        presses.down(1, 15f, 20f)
        presses.up(1, 15f, 20f)
        presses.up(0, 10f, 200f)
        assertEquals(listOf("shift", "q", "?123", "1"), events)
    }

    @Test
    fun `backspace deletes immediately and stops repeating on release or drag out`() {
        presses.down(2, 334f, 125f)
        assertEquals(listOf("del"), events)
        fireTimer(380)
        fireTimer(55)
        presses.up(2, 334f, 125f)
        assertNull(timer)
        assertEquals(3, events.size)
        presses.down(2, 334f, 125f)
        presses.move(2, 260f, 125f)
        presses.up(2, 334f, 125f)
        assertNull(timer)
        assertEquals(4, events.size)
        assertEquals(-1, highlight)
    }

    @Test
    fun `long space opens picker once and consumes release`() {
        presses.down(0, 180f, 200f)
        fireTimer(450)
        presses.up(0, 180f, 200f)
        presses.down(0, 180f, 200f)
        presses.up(0, 180f, 200f)
        assertNull(timer)
        assertEquals(listOf("picker", " "), events)
    }

    @Test
    fun `edge taps tolerate small drift and cancellation drops timers and stale releases`() {
        presses.down(0, 35f, 20f)
        presses.up(0, 39f, 20f)
        presses.down(0, 12f, 20f)
        presses.up(0, 54f, 20f)
        presses.down(0, 180f, 200f)
        presses.cancel()
        presses.up(0, 180f, 200f)
        assertNull(timer)
        assertEquals(listOf("q"), events)
        assertEquals(-1, highlight)
    }
}
