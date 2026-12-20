package com.aikey.keyboard.ui.keyboard

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class KeyGeometryTest {
    @Test
    fun `every mode has disjoint contiguous hit targets at different widths`() {
        for (mode in KeyboardMode.entries) {
            for (width in listOf(277, 316, 393, 720, 1080, 2048)) {
                val rows = KeyGeometry.cells(mode, width, 227).groupBy { it.top }.values
                assertEquals(KeyboardLayouts.rowsFor(mode).size, rows.size)
                var y = 0
                rows.forEachIndexed { index, row ->
                    val inset = if (mode.isAlphabetic && index == 1) width / 20.0 else 0.0
                    assertEquals(inset, row.first().left.toDouble(), 0.51)
                    assertEquals(inset, (width - row.last().right).toDouble(), 0.51)
                    var x = row.first().left
                    for (cell in row) {
                        assertEquals(x, cell.left)
                        assertEquals(y, cell.top)
                        assertTrue(cell.right > x && cell.bottom > y)
                        x = cell.right
                    }
                    y = row.first().bottom
                }
                assertEquals(227, y)
            }
        }
    }

    @Test
    fun `only the home row is staggered and edge keys get a full one and a half units`() {
        val keys = KeyGeometry.cells(KeyboardMode.QWERTY, 360, 228)
        fun width(key: KeyGeometry.Cell) = key.right - key.left
        assertEquals(18, keys[10].left)
        assertEquals(54, width(keys.single { it.spec is KeySpec.Shift }))
        assertEquals(54, width(keys.single { it.spec is KeySpec.Backspace }))
        // Six bottom-row keys share 10.5 units, independent of the letter grid.
        assertEquals(65, width(keys.single { it.spec is KeySpec.Enter }))
        assertEquals(149, width(keys.single { it.spec is KeySpec.Space }))
        assertTrue(keys.filter { it.spec is KeySpec.Character && it.top < 171 }.all { width(it) == 36 })
    }

    @Test
    fun `normal pitch increases and height preferences scale with density`() {
        fun height(dp: Int, density: Float) = KeyGeometry.gridHeight(
            (800 * density).toInt(), (51 * density).toInt(), 4, dp, density, false
        )
        assertEquals(228, height(48, 1f))
        assertEquals(684, height(48, 3f))
        assertTrue(height(42, 2f) < height(48, 2f))
        assertTrue(height(55, 2f) > height(48, 2f))
    }

    @Test
    fun `short screens retain room for the editor with gesture and button insets`() {
        for (landscape in listOf(true, false)) {
            for (inset in listOf(0, 24, 48)) {
                val available = (if (landscape) 320 else 480) - inset
                for (rows in 4..5) {
                    val grid = KeyGeometry.gridHeight(available, 51, rows, 55, 1f, landscape)
                    assertTrue(grid / rows >= 24)
                    val fraction = if (landscape) 0.64 else 0.54
                    assertTrue(grid + 51 <= available * fraction + 0.5)
                }
            }
        }
    }
}
