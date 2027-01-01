package com.saldoclaro.domain.rules

import com.saldoclaro.domain.model.*

import java.math.BigDecimal
import java.math.MathContext
import java.math.RoundingMode

private const val operators = "+−×÷"
private const val maxExpressionLength = 96
private val operand = Regex("-?[0-9]{1,13}(?:\\.[0-9]{0,2})?")

/** Evaluates an amount with multiplication and division before addition and subtraction. */
fun calculateAmount(expression: String): Long? {
    if (expression.length > maxExpressionLength) return null
    if (expression.none { it in operators }) return parseMinor(expression)
    val first = operand.matchAt(expression, 0) ?: return null
    var term = first.value.toBigDecimal()
    var sum = BigDecimal.ZERO
    var index = first.range.last + 1
    while (index < expression.length) {
        val operation = expression[index]
        val next = operand.matchAt(expression, index + 1) ?: return null
        val value = next.value.toBigDecimal()
        when (operation) {
            '+' -> { sum += term; term = value }
            '−' -> { sum += term; term = value.negate() }
            '×' -> term = term.multiply(value, MathContext.DECIMAL128)
            '÷' -> {
                if (value.signum() == 0) return null
                term = term.divide(value, MathContext.DECIMAL128)
            }
            else -> return null
        }
        index = next.range.last + 1
    }
    val rounded = sum.add(term).setScale(2, RoundingMode.HALF_UP)
    return parseMinor(rounded.toPlainString())
}

fun editAmountExpression(expression: String, key: Char): String {
    val start = expression.indexOfLast { it in operators } + 1
    val prefix = expression.take(start)
    val current = expression.drop(start)
    val candidate = when {
        key == '±' -> prefix + if (current.startsWith('-')) current.drop(1) else "-$current"
        key in operators && operand.matches(current) -> expression + key
        key in operators && current.isEmpty() && prefix.isNotEmpty() -> prefix.dropLast(1) + key
        key == '.' || key in '0'..'9' -> {
            val sign = if (current.startsWith('-')) "-" else ""
            val value = current.removePrefix("-")
            val edited = if (key == '.' && value.isEmpty()) "0."
                else if (key in '0'..'9' && value == "0") key.toString()
                else value + key
            if (!operand.matches(sign + edited)) return expression
            prefix + sign + edited
        }
        else -> expression
    }
    return candidate.takeIf { it.length <= maxExpressionLength } ?: expression
}

fun MoneyFormat.formatAmountExpression(expression: String): String =
    operand.replace(expression) { formatInput(it.value) }
