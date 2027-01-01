package com.saldoclaro.domain.model

import java.time.YearMonth

data class FinanceSnapshot(
    val accounts: List<Account> = emptyList(),
    val movements: List<Movement> = emptyList(),
    val budgets: List<Budget> = emptyList(),
    val categories: List<Category> = emptyList(),
    val recurrence: RecurringState = RecurringState(),
    val reconciliations: List<AccountReconciliation> = emptyList(),
    val movementTemplates: List<MovementTemplate> = emptyList(),
) {
    val reconciliationsByAccount: Map<Long, List<AccountReconciliation>> by lazy {
        reconciliations.sortedWith(compareByDescending(AccountReconciliation::day).thenByDescending(AccountReconciliation::id))
            .groupBy(AccountReconciliation::accountId)
    }

    private val netByAccount: Map<Long, Long> by lazy {
        buildMap {
            movements.forEach { movement ->
                movement.forEachAccountDelta { accountId, delta ->
                    put(accountId, getOrDefault(accountId, 0L) + delta)
                }
            }
            reconciliations.forEach {
                put(it.accountId, getOrDefault(it.accountId, 0L) + it.adjustmentMinor)
            }
        }
    }

    val categoryById: Map<String, Category> by lazy { categories.associateBy(Category::id) }
    val accountById: Map<Long, Account> by lazy { accounts.associateBy(Account::id) }

    fun categoryPath(id: String?): List<Category> {
        val visited = mutableSetOf<String>()
        return generateSequence(id?.let(categoryById::get)) { item ->
            item.parentId?.let(categoryById::get)
        }.takeWhile { visited.add(it.id) }.toList().asReversed()
    }

    fun movementTitle(movement: Movement): String =
        movement.category?.let { categoryById[it]?.name } ?: movement.type.label

    fun balance(account: Account): Long = account.openingMinor + (netByAccount[account.id] ?: 0L)

    fun balanceAt(account: Account, throughDay: Long): Long {
        var balance = account.openingMinor
        movements.forEach { movement ->
            if (movement.day <= throughDay) movement.forEachAccountDelta { id, delta ->
                if (account.id == id) balance += delta
            }
        }
        return balance + reconciliationsByAccount[account.id].orEmpty()
            .filter { it.day <= throughDay }.sumOf(AccountReconciliation::adjustmentMinor)
    }

    fun monthlyMovements(month: YearMonth): List<Movement> = movementsIn(MonthCycle().window(month))

    fun movementsIn(window: DateWindow): List<Movement> {
        val start = window.start.toEpochDay()
        val endExclusive = window.endExclusive.toEpochDay()
        return movements.filter { it.day >= start && it.day < endExclusive }
    }
}
