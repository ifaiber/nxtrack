package com.saldoclaro.domain.rules

import com.saldoclaro.domain.model.*

import java.time.LocalDate

data class QuickExpenseOptions(
    val accounts: List<Account>,
    val categories: List<Category>,
    val preferredAccount: Account?,
    val frequentCategories: List<Category>,
)

fun FinanceSnapshot.quickExpenseOptions(currency: CurrencyCode, today: LocalDate): QuickExpenseOptions {
    val active = accounts.filterNot(Account::archived)
    val day = today.toEpochDay()
    val recent = movements.asSequence().filter {
        it.type == MovementType.EXPENSE && it.day in (day - 89)..day &&
            accountById[it.accountId]?.archived == false
    }.toList()
    val counts = recent.groupingBy { it.subcategory ?: it.category }.eachCount()
    val options = categories.filter { category ->
        category.type == MovementType.EXPENSE && categoryPath(category.id).none(Category::archived)
    }.sortedWith(compareByDescending<Category> { counts[it.id] ?: 0 }.thenBy { it.name })
    val latest = recent.maxWithOrNull(compareBy(Movement::day, { it.minuteOfDay ?: -1 }, Movement::id))
    val preferred = active.firstOrNull { it.id == latest?.accountId }
        ?: active.firstOrNull { it.currency == currency } ?: active.firstOrNull()
    return QuickExpenseOptions(active, options, preferred, options.filter { it.id in counts }.take(3))
}
