package app.still.launcher.core

import java.math.BigDecimal
import java.math.MathContext

/** Arithmetic typed into search: + - × ÷ with brackets, and % for "per hundred". */
object Calculator {
    /** The answer, or null unless [text] is a complete sum. */
    fun solve(text: String): String? {
        val input = text.replace(" ", "").replace(",", "")
            .replace('×', '*').replace('x', '*').replace('÷', '/')
        if (input.length > 60 || input.none { it in "+-*/%" } || input.none { it.isDigit() }) return null
        val value = runCatching { Parser(input).all() }.getOrNull() ?: return null
        if (!value.isFinite()) return null
        return BigDecimal(value).round(MathContext(10)).stripTrailingZeros().toPlainString()
    }

    private class Parser(private val s: String) {
        private var at = 0

        fun all() = sum().also { require(at == s.length) }

        private fun take(c: Char) = (at < s.length && s[at] == c).also { if (it) at++ }

        private fun sum(): Double {
            var value = product()
            while (true) value = when {
                take('+') -> value + product()
                take('-') -> value - product()
                else -> return value
            }
        }

        private fun product(): Double {
            var value = factor()
            while (true) value = when {
                take('*') -> value * factor()
                take('/') -> value / factor()
                else -> return value
            }
        }

        private fun factor(): Double {
            if (take('-')) return -factor()
            val value = if (take('(')) {
                sum().also { require(take(')')) }
            } else {
                val from = at
                while (at < s.length && (s[at].isDigit() || s[at] == '.')) at++
                s.substring(from, at).toDouble()
            }
            return if (take('%')) value / 100 else value
        }
    }
}
