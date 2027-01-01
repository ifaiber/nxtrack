package com.saldoclaro.domain.rules

import com.saldoclaro.domain.model.*

import java.text.Normalizer
import java.time.DayOfWeek
import java.time.LocalDate
import java.util.Locale

enum class MovementPeriod {
    DAY, WEEK, MONTH, YEAR, ALL, CUSTOM;

    val canStep: Boolean get() = this != ALL && this != CUSTOM

    fun window(
        anchor: LocalDate,
        cycle: MonthCycle,
        firstDay: DayOfWeek,
        custom: DateWindow?,
    ): DateWindow? = when (this) {
        DAY -> DateWindow(anchor, anchor.plusDays(1))
        WEEK -> anchor.startOfWeek(firstDay).let { DateWindow(it, it.plusWeeks(1)) }
        MONTH -> cycle.window(cycle.monthContaining(anchor))
        YEAR -> anchor.withDayOfYear(1).let { DateWindow(it, it.plusYears(1)) }
        ALL -> null
        CUSTOM -> requireNotNull(custom)
    }

    fun step(anchor: LocalDate, cycle: MonthCycle, offset: Long): LocalDate = when (this) {
        DAY -> anchor.plusDays(offset)
        WEEK -> anchor.plusWeeks(offset)
        MONTH -> cycle.window(cycle.monthContaining(anchor).plusMonths(offset)).start
        YEAR -> anchor.plusYears(offset)
        ALL, CUSTOM -> anchor
    }
}

private val searchMarks = Regex("\\p{M}+")

fun movementSearchKey(text: String): String = Normalizer.normalize(text.trim(), Normalizer.Form.NFD)
    .replace(searchMarks, "")
    .lowercase(Locale.ROOT)

/** Digits of a query that reads as an amount, such as "$ 38.500" or "12,50"; null for any other text. */
private fun amountQueryDigits(query: String): String? {
    if (!query.all { it in '0'..'9' || it.isWhitespace() || it in ".,$" }) return null
    return query.filter { it in '0'..'9' }.ifEmpty { null }
}

/** Separators are ambiguous, so the digits may stand for the whole units alone or for the units with both decimals. */
private fun amountMatches(amountMinor: Long, digits: String): Boolean =
    digits == (amountMinor / 100).toString() ||
        digits == (amountMinor / 100).toString() + (amountMinor % 100).toString().padStart(2, '0')

fun FinanceSnapshot.filterMovements(
    window: DateWindow?,
    categoryId: String?,
    query: String,
    title: (Movement) -> String,
): List<Movement> {
    val periodMovements = window?.let(::movementsIn) ?: movements
    val search = movementSearchKey(query)
    if (categoryId == null && search.isEmpty()) return periodMovements
    val amount = amountQueryDigits(search)

    val paths = mutableMapOf<String?, List<Category>>()
    return periodMovements.filter { movement ->
        val path = paths.getOrPut(movement.subcategory) { categoryPath(movement.subcategory) }
        val inCategory = categoryId == null || categoryId == movement.category ||
            categoryId == movement.subcategory || path.any { it.id == categoryId }
        val amountFound = amount != null &&
            (amountMatches(movement.amountMinor, amount) || movement.receivedMinor?.let { amountMatches(it, amount) } == true)
        inCategory && (search.isEmpty() || amountFound || sequenceOf(
            movement.note,
            title(movement),
            path.joinToString(" › ", transform = Category::name),
            accountById[movement.accountId]?.name,
            accountById[movement.destinationId]?.name,
            movement.externalRecipient,
        ).filterNotNull().any { movementSearchKey(it).contains(search) })
    }
}
