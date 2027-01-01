package com.saldoclaro.accounts

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.saldoclaro.domain.model.CurrencyCode
import com.saldoclaro.domain.rules.SavingsGoalProgress
import com.saldoclaro.ui.*
import com.saldoclaro.ui.R as Strings
import java.time.LocalDate
import java.time.format.DateTimeFormatter

@Composable
internal fun SavingsGoalProgress(progress: SavingsGoalProgress, currency: CurrencyCode) {
    val text = uiStrings()
    val date = remember(text.locale) { DateTimeFormatter.ofPattern("d MMM yyyy", text.locale) }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        AmountRow(text(Strings.string.savings_goal_title), money(progress.goalMinor, currency))
        LinearProgressIndicator(progress = { progress.ratio }, modifier = Modifier.fillMaxWidth())
        AmountRow(text(Strings.string.savings_goal_saved), money(progress.savedMinor, currency))
        if (progress.reached) {
            Text(text(Strings.string.savings_goal_reached), color = MaterialTheme.incomeColor,
                style = MaterialTheme.typography.bodySmall)
        } else {
            AmountRow(text(Strings.string.savings_goal_remaining), money(progress.remainingMinor, currency))
        }
        progress.day?.let {
            Text(text(if (progress.overdue) Strings.string.savings_goal_overdue else Strings.string.savings_goal_due,
                date.format(LocalDate.ofEpochDay(it))),
                color = if (progress.overdue) MaterialTheme.expenseColor else MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall)
        }
        progress.monthlyMinor?.let {
            AmountRow(text(Strings.string.savings_goal_monthly), money(it, currency))
        }
    }
}
