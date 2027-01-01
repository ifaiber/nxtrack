package com.saldoclaro.domain.usecase

import com.saldoclaro.domain.model.*
import com.saldoclaro.domain.repository.FinanceStore

class BudgetUseCases internal constructor(private val store: FinanceStore) {
    suspend fun save(budget: Budget): Unit = store.transactions.inTransaction {
        val name = budget.name.trim()
        requireRule(name.isNotEmpty() && name.length <= 50 && budget.limitMinor in 1..MAX_MINOR, FinanceRule.BUDGET_NAME_AND_LIMIT)
        requireRule(budget.interval in 1..24 &&
            (budget.startDay != null || budget.unit == BudgetUnit.MONTH && budget.interval == 1), FinanceRule.BUDGET_INTERVAL)
        requireRule(budget.accountIds.all {
            val account = it.toLongOrNull()?.let { id -> store.accounts.find(id) }
            account?.currency == budget.currency
        }, FinanceRule.BUDGET_ACCOUNT_CURRENCY)
        requireRule(budget.selectedCategoryIds.all { store.categories.find(it)?.type == MovementType.EXPENSE }, FinanceRule.BUDGET_EXPENSE_CATEGORIES)
        store.budgets.save(budget.copy(name = name))
    }

    suspend fun delete(budget: Budget) = store.budgets.delete(budget)
}
