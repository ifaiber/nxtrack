package com.saldoclaro.domain.rules

import com.saldoclaro.domain.model.*

import java.time.LocalDate
import java.time.YearMonth

data class ReductionCategory(val name: String, val spent: Long, val previous: Long, val recurring: Long)
data class ReductionBudget(val window: DateWindow, val spent: Long, val limit: Long)
data class ReductionAdvice(val categoryIndex: Int, val action: String)

data class ReductionSummary(
    val window: DateWindow, val through: LocalDate, val previousWindow: DateWindow,
    val currency: CurrencyCode, val income: Long, val expense: Long,
    val previousExpense: Long, val categories: List<ReductionCategory>, val budgets: List<ReductionBudget>,
)

fun FinanceSnapshot.reductionSummary(
    cycle: MonthCycle, month: YearMonth, today: LocalDate, currency: CurrencyCode,
): ReductionSummary? {
    val window = cycle.window(month)
    val elapsed = window.elapsedDays(today)
    if (elapsed == 0L) return null
    val cutoff = minOf(today, window.end)
    val last = cycle.window(month.minusMonths(1))
    val previous = if (today >= window.end) last
        else DateWindow(last.start, minOf(last.endExclusive, last.start.plusDays(elapsed)))
    val movementsInCurrency = movements.filter { accountById[it.accountId]?.currency == currency }
    val current = movementsInCurrency.filter { it.day in window.start.toEpochDay()..cutoff.toEpochDay() }
    val totals = current.cashFlow()
    if (totals.expense <= 0L) return null

    val previousExpenses = movementsInCurrency.asSequence()
        .filter { it.type == MovementType.EXPENSE && it.day in previous.start.toEpochDay() until previous.endExclusive.toEpochDay() }
        .groupingBy(Movement::category).fold(0L) { sum, item -> sum + item.amountMinor }
    val categories = current.filter { it.type == MovementType.EXPENSE }
        .groupBy(Movement::category).map { (id, items) ->
            ReductionCategory(
                categoryById[id]?.name.orEmpty().take(80),
                items.sumOf(Movement::amountMinor), previousExpenses[id] ?: 0L,
                items.filter { it.occurrence != null }.sumOf(Movement::amountMinor),
            )
        }.sortedWith(compareByDescending(ReductionCategory::spent).thenBy(ReductionCategory::name)).take(12)

    val budgetSummaries = budgets.asSequence()
        .filter { it.currency == currency && (it.startDay == null || it.startDay <= cutoff.toEpochDay()) }
        .map { budget ->
            val budgetWindow = budget.window(cutoff, cycle = cycle)
            val spent = budgetExpenses(budget, budgetWindow).filter { it.day <= cutoff.toEpochDay() }.sumOf(Movement::amountMinor)
            ReductionBudget(budgetWindow, spent, budget.limitMinor)
        }.sortedByDescending { it.spent.toDouble() / it.limit }.take(8).toList()

    return ReductionSummary(window, cutoff, previous, currency, totals.income, totals.expense,
        previousExpenses.values.sum(), categories, budgetSummaries)
}
