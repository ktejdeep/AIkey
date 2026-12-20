package com.aikey.keyboard.ui.keyboard

/** One pending tap. A second finger commits the first tap in down order,
 * even if the fingers lift in reverse order or both hit the same key. */
internal class KeyPressHandler(
    private val slop: Int,
    private val host: Host
) : Runnable {
    interface Host {
        fun hitTest(x: Float, y: Float): Int
        fun cell(index: Int): KeyGeometry.Cell
        fun highlight(index: Int, pressed: Boolean)
        fun trigger(spec: KeySpec)
        fun switchIme()
        fun schedule(task: Runnable, delayMs: Long)
        fun unschedule(task: Runnable)
    }

    var pointerId = -1
        private set
    private var index = -1

    fun down(id: Int, x: Float, y: Float) {
        if (index >= 0) finish()
        // Finishing Shift or a mode switch can change the next key.
        index = host.hitTest(x, y)
        if (index < 0) return
        pointerId = id
        host.highlight(index, true)
        when (val key = host.cell(index).spec) {
            is KeySpec.Backspace -> {
                host.schedule(this, 380L)
                host.trigger(key)
            }
            is KeySpec.Space -> host.schedule(this, 450L)
            else -> Unit
        }
    }

    fun move(id: Int, x: Float, y: Float) {
        if (index >= 0 && id == pointerId && !host.cell(index).contains(x, y, slop)) cancel()
    }

    fun up(id: Int, x: Float, y: Float) {
        move(id, x, y)
        if (index >= 0 && id == pointerId) finish()
    }

    private fun finish() {
        val key = host.cell(index).spec
        cancel()
        if (key !is KeySpec.Backspace) host.trigger(key)
    }

    override fun run() {
        if (index < 0) return
        when (val key = host.cell(index).spec) {
            is KeySpec.Backspace -> {
                host.schedule(this, 55L)
                host.trigger(key)
            }
            is KeySpec.Space -> {
                cancel()
                host.switchIme()
            }
            else -> Unit
        }
    }

    fun cancel() {
        if (index < 0) return
        val key = host.cell(index).spec
        if (key is KeySpec.Backspace || key is KeySpec.Space) host.unschedule(this)
        host.highlight(index, false)
        pointerId = -1
        index = -1
    }
}
