package com.saldoclaro.domain.model

import java.math.BigDecimal

enum class MoneySeparators(
    val grouping: Char, val decimal: Char, val secondaryGroupSize: Int = 3
) {
    POINT_THOUSANDS('.', ','),
    COMMA_THOUSANDS(',', '.'),
    SPACE_COMMA(' ', ','),
    SPACE_POINT(' ', '.'),
    INDIAN(',', '.', 2);

    fun groupStarts(integerLength: Int): Set<Int> =
        (integerLength - 3 downTo 1 step secondaryGroupSize).toSet()

    fun group(integer: String): String {
        val starts = groupStarts(integer.length)
        return buildString {
            integer.forEachIndexed { index, digit ->
                if (index in starts) append(grouping)
                append(digit)
            }
        }
    }
}

data class MoneyFormat(
    val separators: MoneySeparators = MoneySeparators.POINT_THOUSANDS,
    val currencyFirst: Boolean = true,
    val showZeros: Boolean = false,
) {
    fun format(minor: Long, currency: CurrencyCode): String = withCurrency(formatNumber(minor), currency)

    fun formatNumber(minor: Long): String {
        val value = BigDecimal.valueOf(minor, 2).toPlainString()
        return formatInput(if (showZeros || minor % 100 != 0L) value else value.substringBefore('.'))
    }

    fun formatEditableAmount(raw: String, currency: CurrencyCode): String =
        withCurrency(formatInput(raw), currency)

    private fun withCurrency(number: String, currency: CurrencyCode): String = when {
        !currencyFirst -> "$number ${currency.name}"
        number.startsWith('-') -> "-${currency.name} ${number.drop(1)}"
        else -> "${currency.name} $number"
    }

    fun formatInput(raw: String): String {
        val negative = raw.startsWith('-')
        val unsigned = raw.removePrefix("-")
        return buildString {
            if (negative) append('-')
            append(separators.group(unsigned.substringBefore('.')))
            if ('.' in unsigned) {
                append(separators.decimal)
                append(unsigned.substringAfter('.'))
            }
        }
    }
}

private val editableAmount = Regex("-?[0-9]{0,13}(?:\\.[0-9]{0,2})?")

fun MoneySeparators.normalizeInput(previous: String, proposal: String, signed: Boolean = false): String? {
    val value = proposal.replace('\u00a0', ' ').replace('\u202f', ' ').replace('−', '-')
    if (!signed && '-' in value) return null
    var prefix = 0
    while (prefix < previous.length && prefix < value.length && previous[prefix] == value[prefix]) prefix++
    var suffix = 0
    while (suffix < previous.length - prefix && suffix < value.length - prefix &&
        previous[previous.lastIndex - suffix] == value[value.lastIndex - suffix]) suffix++
    val inserted = value.substring(prefix, value.length - suffix)
    if (inserted.length > 1 && grouping in inserted) {
        val unsigned = value.removePrefix("-")
        val integer = unsigned.substringBefore(decimal)
        val ungrouped = integer.replace(grouping.toString(), "")
        if (group(ungrouped) == integer) {
            val fraction = unsigned.substringAfter(decimal, "")
            val raw = (if (value.startsWith('-')) "-" else "") + ungrouped +
                if (decimal in unsigned) ".$fraction" else ""
            return raw.takeIf(editableAmount::matches)
        }
    }
    return value.replace(',', '.').takeIf(editableAmount::matches)
}
