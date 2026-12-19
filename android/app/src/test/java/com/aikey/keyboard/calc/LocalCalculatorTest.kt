package com.aikey.keyboard.calc

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LocalCalculatorTest {

    @Test
    fun `evaluates basic arithmetic and operator precedence`() {
        assertSuccess("2+2", "4")
        assertSuccess("10 - 3 * 2", "4")
        assertSuccess("(10 - 3) * 2", "14")
        assertSuccess("15 / 4", "3.75")
    }

    @Test
    fun `evaluates decimals, unary signs, percentages, and right-associative powers`() {
        assertSuccess("0.1 + 0.2", "0.3")
        assertSuccess("-5 + 12", "7")
        assertSuccess("50%", "0.5")
        assertSuccess("200 * 15%", "30")
        assertSuccess("2^3", "8")
        assertSuccess("2^3^2", "512")
        assertSuccess("(2 + 3)^2 * 10%", "2.5")
    }

    @Test
    fun `rejects invalid, incomplete, and division by zero expressions`() {
        assertTrue(LocalCalculator.evaluate("") is CalcResult.Invalid)
        assertTrue(LocalCalculator.evaluate("   ") is CalcResult.Invalid)
        assertTrue(LocalCalculator.evaluate("2 +") is CalcResult.Invalid)
        assertTrue(LocalCalculator.evaluate("(2 + 3") is CalcResult.Invalid)
        assertTrue(LocalCalculator.evaluate("10 / 0") is CalcResult.Invalid)
        assertTrue(LocalCalculator.evaluate("2 + abc") is CalcResult.Invalid)
    }

    private fun assertSuccess(expr: String, expectedFormatted: String) {
        val result = LocalCalculator.evaluate(expr)
        assertTrue("Expected Success for '$expr' but got $result", result is CalcResult.Success)
        assertEquals(expectedFormatted, (result as CalcResult.Success).formatted)
    }
}
