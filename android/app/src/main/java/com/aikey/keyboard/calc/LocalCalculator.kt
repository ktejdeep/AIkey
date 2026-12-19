package com.aikey.keyboard.calc

import java.math.BigDecimal
import java.math.RoundingMode
import kotlin.math.pow

sealed interface CalcResult {
    data class Success(val value: Double, val formatted: String) : CalcResult
    data class Invalid(val reason: String) : CalcResult
}

/**
 * Deterministic, 100% local recursive-descent arithmetic evaluator.
 * Never uses eval() and never sends expressions to any network service.
 */
object LocalCalculator {

    private const val MAX_EXPR_LENGTH = 256

    fun evaluate(rawExpression: String): CalcResult {
        val expr = rawExpression.trim()
        if (expr.isEmpty()) {
            return CalcResult.Invalid("Empty expression")
        }
        if (expr.length > MAX_EXPR_LENGTH) {
            return CalcResult.Invalid("Expression too long")
        }

        val parser = Parser(expr)
        return try {
            val value = parser.parseExpression()
            parser.skipWhitespace()
            if (!parser.isAtEnd()) {
                return CalcResult.Invalid("Unexpected character '${parser.peek()}'")
            }
            if (value.isNaN() || value.isInfinite()) {
                return CalcResult.Invalid("Result is undefined or out of range")
            }
            CalcResult.Success(value = value, formatted = formatNumber(value))
        } catch (e: CalcParseException) {
            CalcResult.Invalid(e.message ?: "Invalid expression")
        }
    }

    internal fun formatNumber(value: Double): String {
        val normalized = if (value == -0.0) 0.0 else value
        val bd = BigDecimal.valueOf(normalized)
            .setScale(10, RoundingMode.HALF_UP)
            .stripTrailingZeros()
        val plain = bd.toPlainString()
        return if (plain == "-0") "0" else plain
    }

    private class CalcParseException(message: String) : RuntimeException(message)

    private class Parser(private val input: String) {
        private var pos = 0

        fun isAtEnd(): Boolean = pos >= input.length
        fun peek(): Char = input[pos]

        fun skipWhitespace() {
            while (!isAtEnd() && input[pos].isWhitespace()) {
                pos++
            }
        }

        private fun match(expected: Char): Boolean {
            skipWhitespace()
            if (!isAtEnd() && input[pos] == expected) {
                pos++
                return true
            }
            return false
        }

        fun parseExpression(): Double {
            var left = parseTerm()
            while (true) {
                when {
                    match('+') -> left += parseTerm()
                    match('-') -> left -= parseTerm()
                    else -> return left
                }
            }
        }

        private fun parseTerm(): Double {
            var left = parsePower()
            while (true) {
                when {
                    match('*') -> left *= parsePower()
                    match('/') -> {
                        val divisor = parsePower()
                        if (divisor == 0.0) throw CalcParseException("Division by zero")
                        left /= divisor
                    }
                    else -> return left
                }
            }
        }

        private fun parsePower(): Double {
            val base = parseUnary()
            return if (match('^')) {
                val exponent = parsePower() // right-associative
                base.pow(exponent)
            } else {
                base
            }
        }

        private fun parseUnary(): Double {
            skipWhitespace()
            return when {
                match('+') -> parseUnary()
                match('-') -> -parseUnary()
                else -> parsePostfix()
            }
        }

        private fun parsePostfix(): Double {
            var value = parsePrimary()
            while (match('%')) {
                value /= 100.0
            }
            return value
        }

        private fun parsePrimary(): Double {
            skipWhitespace()
            if (isAtEnd()) throw CalcParseException("Unexpected end of expression")

            if (match('(')) {
                val inner = parseExpression()
                if (!match(')')) {
                    throw CalcParseException("Missing closing parenthesis")
                }
                return inner
            }

            return parseNumber()
        }

        private fun parseNumber(): Double {
            skipWhitespace()
            val start = pos
            var hasDigit = false
            var hasDot = false

            while (!isAtEnd()) {
                val ch = input[pos]
                when {
                    ch.isDigit() -> {
                        hasDigit = true
                        pos++
                    }
                    ch == '.' && !hasDot -> {
                        hasDot = true
                        pos++
                    }
                    else -> break
                }
            }

            if (!hasDigit) {
                throw CalcParseException("Expected number")
            }

            val token = input.substring(start, pos)
            return token.toDoubleOrNull()
                ?: throw CalcParseException("Invalid number '$token'")
        }
    }
}
