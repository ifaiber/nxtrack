package com.saldoclaro.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import com.saldoclaro.core.Budget
import com.saldoclaro.core.BudgetProgress
import com.saldoclaro.core.BudgetWindow
import com.saldoclaro.core.FinanceSnapshot
import com.saldoclaro.core.RecurringState
import com.saldoclaro.core.SmartFeature
import com.saldoclaro.core.budgetProgress
import java.time.LocalDate

@Composable
fun rememberBudgetProgress(
    data: FinanceSnapshot,
    budget: Budget,
    window: BudgetWindow,
    today: LocalDate,
    recurrence: RecurringState?,
    smartFeatures: Set<SmartFeature>,
): BudgetProgress = remember(data, budget, window, today, recurrence, smartFeatures) {
    data.budgetProgress(budget, window, today, recurrence, smartFeatures)
}
