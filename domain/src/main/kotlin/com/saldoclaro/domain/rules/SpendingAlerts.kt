package com.saldoclaro.domain.rules

import com.saldoclaro.domain.model.*
import java.time.LocalDate

private const val NEAR_PERCENT = 80
private const val EXCEEDED_PERCENT = 100
private const val CARD_NOTICE_DAYS = 3
private const val CARD_KEY_DAYS = 62
private const val BUDGET_KEY = "budget"
private const val CARD_KEY = "card"

sealed interface SpendingAlert {
    /** Stable identity: the same key is only announced once. */
    val key: String

    /** Keys that announcing this alert settles. */
    val settles: List<String> get() = listOf(key)
}

data class BudgetAlert(val budget: Budget, val window: BudgetWindow, val percent: Int, val spentMinor: Long) : SpendingAlert {
    private fun key(level: Int) = "$BUDGET_KEY:${budget.id}:${window.start.toEpochDay()}:$level"
    override val key: String get() = key(percent)

    // Having announced 100 %, falling back to 80 % is no news.
    override val settles: List<String> get() = listOf(NEAR_PERCENT, EXCEEDED_PERCENT).filter { it <= percent }.map(::key)
}

data class CardPaymentAlert(val account: Account, val statement: CreditCardStatement) : SpendingAlert {
    override val key: String get() = "$CARD_KEY:${account.id}:${statement.dueDay}"
}

/** Highest level reached by each budget with what was spent up to [today] in its current period. */
fun FinanceSnapshot.budgetAlerts(today: LocalDate, cycle: MonthCycle): List<BudgetAlert> = budgets.mapNotNull { budget ->
    val window = budget.window(today, cycle = cycle)
    if (today < window.start || today >= window.endExclusive) return@mapNotNull null
    val day = today.toEpochDay()
    val spent = budgetExpenses(budget, window).sumOf { if (it.day <= day) it.amountMinor else 0L }
    val percent = when {
        spent >= budget.limitMinor -> EXCEEDED_PERCENT
        // Below the limit (at most 10^14) neither product can overflow.
        spent * 100 >= budget.limitMinor * NEAR_PERCENT -> NEAR_PERCENT
        else -> return@mapNotNull null
    }
    BudgetAlert(budget, window, percent, spent)
}

/** Cards with something left to pay whose due date is at most three days away or already past. */
fun FinanceSnapshot.cardPaymentAlerts(today: LocalDate): List<CardPaymentAlert> =
    accounts.filterNot(Account::archived).mapNotNull { account ->
        creditCardStatement(account, today)
            ?.takeIf { it.dueMinor > 0L && it.dueDay - today.toEpochDay() <= CARD_NOTICE_DAYS }
            ?.let { CardPaymentAlert(account, it) }
    }

/**
 * [current] holds the alerts that apply now, [fresh] the ones among them never announced and [notified] the keys to
 * remember. Anything shown that is not in [current] has to be removed.
 */
data class SpendingAlertPlan(val current: List<SpendingAlert>, val fresh: List<SpendingAlert>, val notified: Set<String>)

/**
 * [notified] is null the first time ever: budgets that are already past a level are then remembered without an alert,
 * so that an update does not start with a burst of them. Cards are announced from the start.
 * A switched off or blocked kind ([showBudgets], [showCards]) announces nothing and keeps what it had announced.
 */
fun FinanceSnapshot.spendingAlertPlan(
    today: LocalDate, cycle: MonthCycle, showBudgets: Boolean, showCards: Boolean, notified: Set<String>?,
): SpendingAlertPlan {
    val budgetAlerts = budgetAlerts(today, cycle)
    val seen = notified ?: budgetAlerts.flatMapTo(mutableSetOf()) { it.settles }
    val current = (if (showBudgets) budgetAlerts else emptyList()) +
        (if (showCards) cardPaymentAlerts(today) else emptyList<SpendingAlert>())
    val fresh = current.filterNot { it.key in seen }
    // Keys of finished periods are dropped so that the list does not grow forever.
    val starts = budgets.associate { it.id.toString() to it.window(today, cycle = cycle).start.toEpochDay() }
    val kept = seen.filter { key ->
        val parts = key.split(':')
        val day = parts.getOrNull(2)?.toLongOrNull() ?: return@filter false
        when (parts[0]) {
            BUDGET_KEY -> starts[parts[1]]?.let { day >= it } == true
            CARD_KEY -> day >= today.toEpochDay() - CARD_KEY_DAYS
            else -> false
        }
    }
    return SpendingAlertPlan(current, fresh, kept.toSet() + fresh.flatMap { it.settles })
}
