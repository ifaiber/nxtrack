package com.saldoclaro.domain.rules

import com.saldoclaro.domain.model.*
import java.time.LocalDate

/** What the home screen widget may show. It lives outside the app lock, so [Hidden] carries no data at all. */
sealed interface BudgetWidgetState {
    data object Hidden : BudgetWidgetState
    data object NoBudget : BudgetWidgetState

    /** [availability] is null while the first period of the budget, starting on [start], has not begun. */
    data class Shown(
        val name: String,
        val currency: CurrencyCode,
        val start: LocalDate,
        val availability: DailyBudgetAvailability?,
    ) : BudgetWidgetState
}

/**
 * The budget saved in [id]; without it, or when it no longer exists, the first one of the main currency covering every
 * expense, then the first of that currency, then the first. It needs a snapshot that includes the recurrences.
 */
fun FinanceSnapshot.budgetWidget(id: Long?, mainCurrency: CurrencyCode, today: LocalDate, cycle: MonthCycle): BudgetWidgetState {
    val budget = budgets.find { it.id == id }
        ?: budgets.find { it.currency == mainCurrency && it.coversAllExpenses }
        ?: budgets.find { it.currency == mainCurrency }
        ?: budgets.firstOrNull()
        ?: return BudgetWidgetState.NoBudget
    val window = budget.window(today, cycle = cycle)
    return BudgetWidgetState.Shown(budget.name, budget.currency, window.start,
        budgetProgress(budget, window, today, recurrence).dailyAvailability)
}

/** With the app lock on the data is not even read. */
suspend fun budgetWidgetState(
    preferences: AppPreferences, today: LocalDate, load: suspend () -> FinanceSnapshot,
): BudgetWidgetState =
    if (preferences.appLock) BudgetWidgetState.Hidden
    else load().budgetWidget(preferences.widgetBudgetId, preferences.currency, today, preferences.monthCycle)
