package com.saldoclaro.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import com.saldoclaro.domain.model.Budget
import com.saldoclaro.domain.rules.BudgetProgress
import com.saldoclaro.domain.rules.BudgetWindow
import com.saldoclaro.domain.model.FinanceSnapshot
import com.saldoclaro.domain.model.RecurringState
import com.saldoclaro.domain.model.SmartFeature
import com.saldoclaro.domain.rules.budgetProgress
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
