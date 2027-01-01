package com.saldoclaro.domain.rules

import com.saldoclaro.domain.model.*

import java.time.LocalDate
import java.time.YearMonth

data class SpendingMix(val cashFlow: DailyFlow, val recurringMinor: Long) {
    val unlinkedMinor: Long get() = cashFlow.expense - recurringMinor
    val savingsShare: Double? get() =
        cashFlow.income.takeIf { it > 0 }?.let { cashFlow.net.toDouble() / it }
}

data class CategoryComparison(val averageMinor: Double, val change: Double?, val periods: Int)

data class SmallExpenses(val count: Int, val totalMinor: Long)

data class SpendingAnalysis(
    val mix: SpendingMix,
    val comparisons: Map<String?, CategoryComparison>,
    val smallExpenses: SmallExpenses,
)

fun CurrencyCode.smallExpenseThresholds(): List<Long> = when (this) {
    CurrencyCode.COP -> listOf(1_000_000, 2_000_000, 3_000_000, 5_000_000)
    CurrencyCode.USD -> listOf(200, 500, 1_000, 2_000)
}

fun FinanceSnapshot.spendingAnalysis(
    cycle: MonthCycle, month: YearMonth, today: LocalDate, currency: CurrencyCode, threshold: Long,
    includeComparisons: Boolean = true, includeSmallExpenses: Boolean = true,
): SpendingAnalysis {
    val window = cycle.window(month)
    val cutoff = minOf(today, window.end)
    val actual = movements.asSequence().filter { it.day <= cutoff.toEpochDay() &&
        accountById[it.accountId]?.currency == currency && it.type != MovementType.TRANSFER }.toList()
    val current = actual.filter { it.day >= window.start.toEpochDay() }
    val expenses = current.filter { it.type == MovementType.EXPENSE }
    val small = if (includeSmallExpenses) expenses.filter { it.occurrence == null && it.amountMinor < threshold }
        else emptyList()
    val mix = SpendingMix(current.cashFlow(), expenses.filter { it.occurrence != null }.sumOf(Movement::amountMinor))

    val comparisons = if (includeComparisons) categoryComparisons(actual, expenses, cycle, month, today) else emptyMap()
    return SpendingAnalysis(mix, comparisons, SmallExpenses(small.size, small.sumOf(Movement::amountMinor)))
}

private fun categoryComparisons(
    actual: List<Movement>, expenses: List<Movement>, cycle: MonthCycle, month: YearMonth, today: LocalDate,
): Map<String?, CategoryComparison> {
    val window = cycle.window(month)
    val firstByCategory = actual.asSequence().filter { it.type == MovementType.EXPENSE }
        .groupingBy(Movement::category).fold(Long.MAX_VALUE) { earliest, item -> minOf(earliest, item.day) }
    val elapsedDays = window.elapsedDays(today)
    val prior = (1L..3L).map { index ->
        val period = cycle.window(month.minusMonths(index))
        val from = period.start.toEpochDay()
        val to = if (today >= window.end) period.endExclusive.toEpochDay()
            else minOf(from + elapsedDays, period.endExclusive.toEpochDay())
        val totals = actual.asSequence().filter { it.type == MovementType.EXPENSE && it.day in from until to }
            .groupingBy(Movement::category).fold(0L) { total, item -> total + item.amountMinor }
        period to totals
    }
    return expenses.groupingBy(Movement::category).fold(0L) { total, item -> total + item.amountMinor }
        .mapNotNull { (id, currentTotal) ->
            val first = firstByCategory.getValue(id)
            val samples = prior.filter { (period, _) -> first < period.endExclusive.toEpochDay() }
                .map { (_, totals) -> totals.getOrDefault(id, 0L) }
            if (samples.isEmpty()) null else {
                val average = samples.average()
                val change = if (average > 0) (currentTotal - average) / average else null
                id to CategoryComparison(average, change, samples.size)
            }
        }.toMap()
}
