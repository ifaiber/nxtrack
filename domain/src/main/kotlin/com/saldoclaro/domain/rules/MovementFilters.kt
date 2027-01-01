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

fun FinanceSnapshot.filterMovements(
    window: DateWindow?,
    categoryId: String?,
    query: String,
    title: (Movement) -> String,
): List<Movement> {
    val periodMovements = window?.let(::movementsIn) ?: movements
    val search = movementSearchKey(query)
    if (categoryId == null && search.isEmpty()) return periodMovements

    val paths = mutableMapOf<String?, List<Category>>()
    return periodMovements.filter { movement ->
        val path = paths.getOrPut(movement.subcategory) { categoryPath(movement.subcategory) }
        val inCategory = categoryId == null || categoryId == movement.category ||
            categoryId == movement.subcategory || path.any { it.id == categoryId }
        inCategory && (search.isEmpty() || sequenceOf(
            movement.note,
            title(movement),
            path.joinToString(" › ", transform = Category::name),
            accountById[movement.accountId]?.name,
            accountById[movement.destinationId]?.name,
            movement.externalRecipient,
        ).filterNotNull().any { movementSearchKey(it).contains(search) })
    }
}
