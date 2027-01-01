package com.saldoclaro.domain.rules

import com.saldoclaro.domain.model.*

import java.time.YearMonth

data class DailyFlow(val income: Long = 0L, val expense: Long = 0L) {
    val net: Long get() = income - expense
    operator fun plus(other: DailyFlow) = DailyFlow(income + other.income, expense + other.expense)
}

fun List<Movement>.cashFlow(): DailyFlow = fold(DailyFlow()) { total, movement ->
    when (movement.type) {
        MovementType.INCOME -> total.copy(income = total.income + movement.amountMinor)
        MovementType.EXPENSE -> total.copy(expense = total.expense + movement.amountMinor)
        MovementType.TRANSFER -> total
    }
}

fun FinanceSnapshot.dailyCashFlow(month: YearMonth, currency: CurrencyCode): List<DailyFlow> =
    dailyCashFlow(MonthCycle().window(month), currency)

fun FinanceSnapshot.dailyCashFlow(window: DateWindow, currency: CurrencyCode, throughDay: Long = Long.MAX_VALUE): List<DailyFlow> {
    val byDay = movementsIn(window)
        .filter { it.day <= throughDay && accountById[it.accountId]?.currency == currency }
        .groupBy(Movement::day)
    val firstDay = window.start.toEpochDay()
    return List(window.totalDays.toInt()) { index -> byDay[firstDay + index].orEmpty().cashFlow() }
}

data class CategoryTotal(val id: String?, val name: String, val amountMinor: Long)

fun FinanceSnapshot.categoryTotals(type: MovementType, currency: CurrencyCode, month: YearMonth?): List<CategoryTotal> =
    categoryTotalsIn(type, currency, month?.let { MonthCycle().window(it) })

fun FinanceSnapshot.categoryTotalsIn(
    type: MovementType, currency: CurrencyCode, window: DateWindow?, throughDay: Long = Long.MAX_VALUE
): List<CategoryTotal> {
    require(type == MovementType.INCOME || type == MovementType.EXPENSE)
    val period = if (window == null) movements else movementsIn(window)
    val totals = mutableMapOf<String?, Long>()
    period.forEach { movement ->
        if (movement.day <= throughDay && movement.type == type && accountById[movement.accountId]?.currency == currency) {
            val id = movement.category
            totals[id] = (totals[id] ?: 0L) + movement.amountMinor
        }
    }
    return totals.map { (id, amount) ->
        CategoryTotal(id, categoryById[id]?.name ?: "Sin categoría", amount)
    }.sortedWith(compareByDescending<CategoryTotal> { it.amountMinor }.thenBy { it.name }.thenBy { it.id })
}
