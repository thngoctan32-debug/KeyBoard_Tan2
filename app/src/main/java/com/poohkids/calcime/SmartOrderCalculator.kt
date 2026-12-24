package com.poohkids.calcime

import java.math.BigDecimal
import java.math.MathContext
import java.math.RoundingMode
import kotlin.math.abs

data class AutoCalcResult(
    val normalizedExpression: String,
    val totalValue: BigDecimal,
    val textToInsert: String
)

object SmartOrderCalculator {
    private val weightPriceRegex =
        Regex("""(?:kg\s*)?\([^()]*?~\s*([0-9]+(?:[.,][0-9]+)?\s*[kK]?)\)""", RegexOption.IGNORE_CASE)
    private val numberTokenRegex = Regex("""([0-9]+(?:[.,][0-9]+)?)\s*([kK]?)""")
    private val operatorGuardRegex = Regex("""[+\-*×x]|\([^()]*?~""")

    fun evaluateAuto(rawBeforeCursor: String): AutoCalcResult? {
        if (rawBeforeCursor.isBlank()) return null

        val lastLine = rawBeforeCursor.substringAfterLast('\n')
        val afterColon = lastLine.substringAfter(':', lastLine)
        val working = if (afterColon.contains('=')) {
            val afterFirstEq = afterColon.substringAfter('=').substringBeforeLast('=').trim()
            val hasTrailingOp = Regex(
                """[+\-*×x]\s*(?:ship|phí\s*ship|cước|phụ\s*thu)?\s*[0-9]+""",
                RegexOption.IGNORE_CASE
            ).containsMatchIn(afterFirstEq)
            if (hasTrailingOp) afterFirstEq else afterColon.substringBeforeLast('=').trim()
        } else {
            afterColon.trim()
        }
        if (working.isEmpty()) return null
        if (!operatorGuardRegex.containsMatchIn(working)) return null

        val withoutWeightParens = weightPriceRegex.replace(working) { match ->
            " ${match.groupValues[1].trim()} "
        }

        val cleaned = withoutWeightParens
            .replace(Regex("""\b(kg|ship|phí\s*ship|cước|phụ\s*thu)\b""", RegexOption.IGNORE_CASE), " ")
            .replace('×', '*')
            .replace('x', '*')
            .replace('−', '-')
            .replace('–', '-')

        val expr = numberTokenRegex.replace(cleaned) { match ->
            val numStr = match.groupValues[1].replace(',', '.')
            val base = numStr.toBigDecimalOrNull() ?: return@replace match.value
            base.stripTrailingZeros().toPlainString()
        }

        val value = evalArithmetic(expr) ?: return null
        val formattedNumber = formatCompact(value)
        val afterEquals = lastLine.substringAfterLast('=', "")
        val alreadyHasK = afterEquals.trim().endsWith("k", ignoreCase = true)
        val textToInsert = if (alreadyHasK) formattedNumber else "${formattedNumber}k"

        return AutoCalcResult(
            normalizedExpression = expr.replace(Regex("""\s+"""), " ").trim(),
            totalValue = value,
            textToInsert = textToInsert
        )
    }

    private fun evalArithmetic(input: String): BigDecimal? {
        val tokens = tokenize(input) ?: return null
        if (tokens.isEmpty()) return null
        val parser = Parser(tokens)
        val result = parser.parseExpression() ?: return null
        return if (parser.pos == tokens.size) result else null
    }

    private fun tokenize(s: String): List<String>? {
        val out = mutableListOf<String>()
        var i = 0
        while (i < s.length) {
            val c = s[i]
            when {
                c.isWhitespace() -> i++
                c.isDigit() || c == '.' -> {
                    val start = i
                    var dotCount = 0
                    while (i < s.length && (s[i].isDigit() || s[i] == '.')) {
                        if (s[i] == '.') dotCount++
                        i++
                    }
                    if (dotCount > 1) return null
                    out.add(s.substring(start, i))
                }
                c == '+' || c == '-' || c == '*' || c == '(' || c == ')' -> {
                    out.add(c.toString())
                    i++
                }
                else -> i++
            }
        }
        return out
    }

    private class Parser(private val tokens: List<String>) {
        var pos = 0

        fun parseExpression(): BigDecimal? {
            var acc = parseTerm() ?: return null
            while (pos < tokens.size && (tokens[pos] == "+" || tokens[pos] == "-")) {
                val op = tokens[pos++]
                val rhs = parseTerm() ?: return null
                acc = if (op == "+") acc.add(rhs) else acc.subtract(rhs)
            }
            return acc
        }

        private fun parseTerm(): BigDecimal? {
            var acc = parseFactor() ?: return null
            while (pos < tokens.size && tokens[pos] == "*") {
                pos++
                val rhs = parseFactor() ?: return null
                acc = acc.multiply(rhs, MathContext(12, RoundingMode.HALF_UP))
            }
            return acc
        }

        private fun parseFactor(): BigDecimal? {
            if (pos >= tokens.size) return null
            return when (val t = tokens[pos++]) {
                "+" -> parseFactor()
                "-" -> parseFactor()?.negate()
                "(" -> {
                    val inner = parseExpression() ?: return null
                    if (pos >= tokens.size || tokens[pos] != ")") return null
                    pos++
                    inner
                }
                else -> t.toBigDecimalOrNull()
            }
        }
    }

    fun formatCompact(value: BigDecimal): String {
        val v = value.setScale(2, RoundingMode.HALF_UP).stripTrailingZeros()
        val str = if (abs(v.toDouble()) < 1e-9) "0" else v.toPlainString()
        return str.replace('.', ',')
    }
}
