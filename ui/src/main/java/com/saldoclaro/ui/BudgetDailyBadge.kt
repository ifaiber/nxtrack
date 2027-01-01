package com.saldoclaro.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.saldoclaro.domain.model.CurrencyCode
import com.saldoclaro.domain.rules.DailyBudgetAvailability
import com.saldoclaro.ui.R as Strings

@Composable
fun BudgetDailyBadge(availability: DailyBudgetAvailability, currency: CurrencyCode) {
    val text = uiStrings()
    val colors = MaterialTheme.colorScheme
    val inDeficit = availability.deficitMinor > 0
    val dailyLabel = if (availability.hasUnknownAmounts && availability.dailyMinor > 0)
        Strings.string.budget_daily_estimate else Strings.string.budget_daily_available
    Surface(
        shape = MaterialTheme.shapes.small,
        color = if (inDeficit) colors.errorContainer else colors.secondaryContainer,
        contentColor = if (inDeficit) colors.onErrorContainer else colors.onSecondaryContainer,
    ) {
        Column(Modifier.padding(horizontal = 10.dp, vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(text(dailyLabel, money(availability.dailyMinor, currency)),
                style = MaterialTheme.typography.labelLarge)
            if (inDeficit) Text(text(Strings.string.budget_projected_deficit, money(availability.deficitMinor, currency)),
                style = MaterialTheme.typography.bodySmall)
            if (availability.hasUnknownAmounts) Text(text(Strings.string.budget_unknown_amounts), style = MaterialTheme.typography.bodySmall)
        }
    }
}
