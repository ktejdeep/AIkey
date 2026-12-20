package com.aikey.keyboard.ui.keyboard

import kotlin.math.roundToInt

internal object KeyGeometry {
    // Include the visual gaps in the row pitch. Leave room for the editor even
    // in landscape and when a five-row keypad is open on a short screen.
    fun gridHeight(
        usableHeight: Int,
        chromeHeight: Int,
        rowCount: Int,
        preferredKeyDp: Int,
        density: Float,
        landscape: Boolean
    ): Int {
        val budget = (usableHeight * if (landscape) 0.64f else 0.54f).roundToInt()
        val pitch = (preferredKeyDp + 9) * density *
            (if (rowCount >= 5) 0.88f else 1f) * (if (landscape) 0.82f else 1f)
        return minOf((pitch * rowCount).roundToInt(), budget - chromeHeight).coerceAtLeast(0)
    }

    data class Cell(val spec: KeySpec, val left: Int, val top: Int, val right: Int, val bottom: Int) {
        fun contains(x: Float, y: Float, slop: Int = 0): Boolean =
            x >= left - slop && x < right + slop && y >= top - slop && y < bottom + slop
    }

    fun cells(mode: KeyboardMode, width: Int, height: Int): List<Cell> = buildList {
        val rows = KeyboardLayouts.rowsFor(mode)
        rows.forEachIndexed { index, row ->
            val top = height * index / rows.size
            val bottom = height * (index + 1) / rows.size
            // Only the home row is staggered. Shift and delete fill the edges.
            val inset = if (mode.isAlphabetic && index == 1) 0.5f else 0f
            val units = row.fold(2 * inset) { sum, key -> sum + key.weight }
            var position = inset
            var left = (width * position / units).roundToInt()
            for (key in row) {
                position += key.weight
                val right = (width * position / units).roundToInt()
                add(Cell(key, left, top, right, bottom))
                left = right
            }
        }
    }
}
