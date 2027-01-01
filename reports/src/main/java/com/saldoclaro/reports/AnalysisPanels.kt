package com.saldoclaro.reports

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.saldoclaro.domain.model.*
import com.saldoclaro.domain.rules.*
import com.saldoclaro.ui.*
import com.saldoclaro.ui.R as Strings

@Composable
internal fun SavingsRate(mix: SpendingMix) {
    val text = uiStrings()
    val percent = percentageFormatter()
    Panel {
        Text(text(Strings.string.report_savings_rate), style = MaterialTheme.typography.titleLarge)
        Text(mix.savingsShare?.let(percent::format) ?: text(Strings.string.report_no_income),
            style = MaterialTheme.typography.titleMedium)
    }
}

@Composable
internal fun ExpenseMix(mix: SpendingMix, currency: CurrencyCode) {
    val text = uiStrings()
    val percent = percentageFormatter()
    Panel {
        Text(text(Strings.string.report_expense_mix), style = MaterialTheme.typography.titleLarge)
        if (mix.cashFlow.expense == 0L) {
            Text(text(Strings.string.report_no_expenses))
        } else {
            val recurring = (mix.recurringMinor.toDouble() / mix.cashFlow.expense).coerceIn(0.0, 1.0)
            Row(Modifier.fillMaxWidth().height(10.dp).clip(RoundedCornerShape(6.dp))) {
                if (recurring > 0.0) Spacer(Modifier.weight(recurring.toFloat()).fillMaxHeight()
                    .background(MaterialTheme.colorScheme.primary))
                if (recurring < 1.0) Spacer(Modifier.weight((1.0 - recurring).toFloat()).fillMaxHeight()
                    .background(MaterialTheme.colorScheme.tertiary))
            }
            AmountRow("${text(Strings.string.report_recurring)} · ${percent.format(recurring)}", money(mix.recurringMinor, currency))
            AmountRow("${text(Strings.string.report_unlinked)} · ${percent.format(1.0 - recurring)}", money(mix.unlinkedMinor, currency))
        }
    }
}

@Composable
internal fun SpendingInsights(
    data: FinanceSnapshot, small: SmallExpenses?, threshold: Long, currency: CurrencyCode,
    closed: Boolean, suggestions: List<RecurrenceSuggestion>, onSuggest: (RecurrenceSuggestion) -> Unit,
) {
    val text = uiStrings()
    Panel {
        Text(text(Strings.string.report_insights), style = MaterialTheme.typography.titleLarge)
        if (small != null) {
            AmountRow(text(Strings.string.report_small_expense_count, small.count), money(small.totalMinor, currency))
            Text(text(Strings.string.report_small_threshold, money(threshold, currency)), style = MaterialTheme.typography.bodySmall)
            if (closed && small.totalMinor in 1..Long.MAX_VALUE / 12) {
                AmountRow(text(Strings.string.report_small_annual), money(small.totalMinor * 12, currency))
            }
        }
        suggestions.forEachIndexed { index, suggestion ->
            if (small != null || index > 0) HorizontalDivider()
            val template = suggestion.template
            PanelLink(template.note.ifBlank { text.movementTitle(data, template) },
                text(Strings.string.report_suggestion_action), { onSuggest(suggestion) },
                amount = money(template.amountMinor, currency))
            val account = data.accountById[template.accountId]?.name.orEmpty()
            Text("$account · ${text.movementTitle(data, template)}", style = MaterialTheme.typography.bodySmall)
            Text(text(Strings.string.report_suggestion_match), style = MaterialTheme.typography.bodySmall)
        }
    }
}
