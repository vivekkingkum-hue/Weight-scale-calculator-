package com.example.calculator

import java.math.BigDecimal
import java.math.MathContext
import java.math.RoundingMode

/**
 * Exact BigDecimal recursive-descent arithmetic evaluator supporting:
 * +, -, × (*), ÷ (/), %, parentheses (), unary +/-, and decimals.
 */
object CalculatorEngine {
    private val mathContext = MathContext(16, RoundingMode.HALF_UP)

    fun evaluate(rawExpression: String): Result<BigDecimal> {
        val expr = sanitize(rawExpression)
        if (expr.isEmpty()) return Result.success(BigDecimal.ZERO)
        return runCatching {
            val parser = Parser(expr)
            val value = parser.parseExpression()
            parser.skipWhitespace()
            if (!parser.isAtEnd()) {
                throw IllegalArgumentException("Invalid syntax near '${parser.peek()}'")
            }
            value
        }
    }

    fun formatResult(value: BigDecimal): String {
        val cleaned = if (value.compareTo(BigDecimal.ZERO) == 0) {
            BigDecimal.ZERO
        } else {
            value.setScale(6, RoundingMode.HALF_UP).stripTrailingZeros()
        }
        return cleaned.toPlainString()
    }

    fun sanitize(input: String): String =
        input
            .replace('×', '*')
            .replace('÷', '/')
            .replace('−', '-')
            .replace(",", "")
            .trim()

    fun appendPercent(expression: String): String {
        val trimmed = expression.trimEnd()
        if (trimmed.isEmpty()) return trimmed
        return "$trimmed%"
    }

    private class Parser(private val src: String) {
        private var pos = 0

        fun isAtEnd(): Boolean = pos >= src.length
        fun peek(): Char = if (isAtEnd()) '\u0000' else src[pos]
        fun skipWhitespace() {
            while (!isAtEnd() && src[pos].isWhitespace()) pos++
        }

        fun parseExpression(): BigDecimal {
            var left = parseTerm()
            while (true) {
                skipWhitespace()
                when (peek()) {
                    '+' -> {
                        pos++
                        val right = parseTermWithRelativePercent(left)
                        left = left.add(right, mathContext)
                    }
                    '-' -> {
                        pos++
                        val right = parseTermWithRelativePercent(left)
                        left = left.subtract(right, mathContext)
                    }
                    else -> break
                }
            }
            return left
        }

        /**
         * Handles business calculator percentage convenience:
         * e.g. "100 - 5%" evaluates to "100 - (100 * 0.05) = 95"
         * while "200 * 10%" evaluates to "200 * 0.10 = 20".
         */
        private fun parseTermWithRelativePercent(base: BigDecimal): BigDecimal {
            val saved = pos
            skipWhitespace()
            val numStart = pos
            var hasOperatorBeforePct = false
            while (pos < src.length && (src[pos].isDigit() || src[pos] == '.')) pos++
            if (pos > numStart && peek() == '%') {
                val pctValue = BigDecimal(src.substring(numStart, pos))
                pos++ // consume '%'
                skipWhitespace()
                // Only apply relative percent if not immediately followed by * or /
                if (peek() != '*' && peek() != '/') {
                    return base.multiply(pctValue, mathContext)
                        .divide(BigDecimal(100), mathContext)
                } else {
                    hasOperatorBeforePct = true
                }
            }
            if (!hasOperatorBeforePct) {
                pos = saved
                return parseTerm()
            }
            pos = saved
            return parseTerm()
        }

        private fun parseTerm(): BigDecimal {
            var left = parseFactor()
            while (true) {
                skipWhitespace()
                when (peek()) {
                    '*' -> {
                        pos++
                        left = left.multiply(parseFactor(), mathContext)
                    }
                    '/' -> {
                        pos++
                        val right = parseFactor()
                        if (right.compareTo(BigDecimal.ZERO) == 0) {
                            throw ArithmeticException("Cannot divide by zero")
                        }
                        left = left.divide(right, mathContext)
                    }
                    else -> break
                }
            }
            return left
        }

        private fun parseFactor(): BigDecimal {
            skipWhitespace()
            if (isAtEnd()) throw IllegalArgumentException("Unexpected end of expression")

            var value: BigDecimal = when (peek()) {
                '+' -> {
                    pos++
                    parseFactor()
                }
                '-' -> {
                    pos++
                    parseFactor().negate()
                }
                '(' -> {
                    pos++
                    val inner = parseExpression()
                    skipWhitespace()
                    if (peek() == ')') pos++
                    inner
                }
                else -> parseNumber()
            }

            skipWhitespace()
            while (peek() == '%') {
                pos++
                value = value.divide(BigDecimal(100), mathContext)
                skipWhitespace()
            }
            return value
        }

        private fun parseNumber(): BigDecimal {
            val start = pos
            var dotSeen = false
            while (!isAtEnd()) {
                val ch = src[pos]
                if (ch.isDigit()) {
                    pos++
                } else if (ch == '.' && !dotSeen) {
                    dotSeen = true
                    pos++
                } else {
                    break
                }
            }
            if (pos == start || src.substring(start, pos) == ".") {
                throw IllegalArgumentException("Expected number at position $pos")
            }
            return BigDecimal(src.substring(start, pos))
        }
    }
}
