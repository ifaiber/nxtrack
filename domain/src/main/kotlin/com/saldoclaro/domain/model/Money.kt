package com.saldoclaro.domain.model

import java.math.BigDecimal
import java.time.LocalDate

enum class CurrencyCode { COP, USD }

internal const val MAX_MINOR = 100_000_000_000_000L
private val amountPattern = Regex("-?\\d{1,13}(?:[.,]\\d{1,2})?")

fun parseMinor(value: String): Long? {
    val clean = value.trim()
    if (!amountPattern.matches(clean)) return null
    val minor = clean.replace(',', '.').toBigDecimal().movePointRight(2).longValueExact()
    return minor.takeIf { it in -MAX_MINOR..MAX_MINOR }
}

fun amountInput(minor: Long): String = BigDecimal.valueOf(minor, 2).stripTrailingZeros().toPlainString()

fun today(): Long = LocalDate.now().toEpochDay()
