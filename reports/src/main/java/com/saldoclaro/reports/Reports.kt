package com.saldoclaro.reports

import com.saldoclaro.ui.R as Strings
import com.saldoclaro.ui.uiStrings

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.saldoclaro.domain.model.*
import com.saldoclaro.domain.rules.*
import com.saldoclaro.ui.*
import java.time.LocalDate
import java.time.YearMonth

@Composable
fun ReportsScreen(
    data: FinanceSnapshot, mainCurrency: CurrencyCode, cycle: MonthCycle, recurrence: RecurringState?,
    thresholds: Map<CurrencyCode, Long>, smartFeatures: Set<SmartFeature>, layout: ReportLayout,
    onEditSections: () -> Unit, onSuggest: (RecurrenceSuggestion) -> Unit,
    reductionSession: ReductionSession, assistantConfigured: Boolean, online: Boolean, onConfigureAssistant: () -> Unit,
) {
    val text = uiStrings()
    val today = LocalDate.now()
    var period by rememberSaveable(cycle.startDay) { mutableStateOf(cycle.monthContaining(today).toString()) }
    var currency by rememberSaveable(mainCurrency) { mutableStateOf(mainCurrency) }
    var choosingMonth by rememberSaveable { mutableStateOf(false) }
    val month = YearMonth.parse(period)
    val previousMonth = month.minusMonths(1)
    val window = cycle.window(month)
    val currentMonth = cycle.monthContaining(today)
    val threshold = thresholds[currency] ?: currency.smallExpenseThresholds()[1]
    val visible = layout.visible
    val showComparison = ReportSection.CATEGORIES in visible && SmartFeature.CATEGORY_COMPARISON in smartFeatures
    val showInsights = ReportSection.INSIGHTS in visible
    val showSmallExpenses = showInsights && SmartFeature.SMALL_EXPENSES in smartFeatures
    val showHealth = SmartFeature.FINANCIAL_HEALTH in smartFeatures &&
        (ReportSection.SAVINGS_RATE in visible || ReportSection.EXPENSE_MIX in visible)
    val analysis = if (showComparison || showSmallExpenses || showHealth) {
        remember(data, month, today, currency, cycle, threshold, showComparison, showSmallExpenses) {
            data.spendingAnalysis(cycle, month, today, currency, threshold, showComparison, showSmallExpenses)
        }
    } else null
    val suggestions = if (showInsights && SmartFeature.RECURRENCE_SUGGESTIONS in smartFeatures && recurrence != null && month == currentMonth) {
        remember(data, recurrence, today, currency) { data.recurrenceSuggestions(recurrence, currency, today) }
    } else emptyList()
    val days = remember(data, window, today, currency) { data.dailyCashFlow(window, currency, today.toEpochDay()) }
    val flow = days.fold(DailyFlow(), DailyFlow::plus)
    val elapsed = window.elapsedDays(today)
    val previousWindow = cycle.window(previousMonth)
    val previous = remember(data, previousWindow, currency, elapsed, today, window) {
        val through = if (today >= window.end) previousWindow.end.toEpochDay()
            else previousWindow.start.toEpochDay() + elapsed - 1
        data.dailyCashFlow(previousWindow, currency, through).fold(DailyFlow(), DailyFlow::plus)
    }
    Page(text(Strings.string.copy_analisis), text(Strings.string.copy_ingresos_y_gastos_por_mes)) {
        MonthStepper(month, cycle, onChoose = { choosingMonth = true }) { period = it.toString() }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            CurrencyCode.entries.forEach { option ->
                FilterChip(currency == option, { currency = option }, { Text(option.name) })
            }
        }
        visible.forEach { section ->
            key(section) {
                when (section) {
                    ReportSection.DAILY_ACTIVITY -> Panel {
                        Text(text(Strings.string.copy_actividad_diaria), style = MaterialTheme.typography.titleLarge)
                        if (flow == DailyFlow()) {
                            Text(text(Strings.string.no_flow_currency, currency.name))
                        } else {
                            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                                Text(text(Strings.string.copy_ingresos), color = MaterialTheme.incomeColor)
                                Text(text(Strings.string.copy_gastos), color = MaterialTheme.expenseColor)
                            }
                            DailyBars(days, window)
                        }
                        HorizontalDivider()
                        AmountRow(text(Strings.string.copy_ingresos), money(flow.income, currency), MaterialTheme.incomeColor)
                        AmountRow(text(Strings.string.copy_gastos), money(flow.expense, currency), MaterialTheme.expenseColor)
                        AmountRow(text(Strings.string.copy_flujo_neto), money(flow.net, currency))
                    }
                    ReportSection.DAILY_AVERAGE -> Panel {
                        Text(text(Strings.string.copy_promedio_diario), style = MaterialTheme.typography.titleLarge)
                        Text(text(Strings.string.days_in_month, elapsed.toInt()), style = MaterialTheme.typography.bodySmall)
                        AmountRow(text(Strings.string.copy_ingresos), money(flow.income / elapsed.coerceAtLeast(1), currency), MaterialTheme.incomeColor)
                        AmountRow(text(Strings.string.copy_gastos), money(flow.expense / elapsed.coerceAtLeast(1), currency), MaterialTheme.expenseColor)
                    }
                    ReportSection.MONTHLY_COMPARISON -> Panel {
                        Text(text(Strings.string.copy_comparacion_mensual), style = MaterialTheme.typography.titleLarge)
                        Text(text(Strings.string.compare_with_month, cycle.periodLabel(previousMonth)), style = MaterialTheme.typography.bodySmall)
                        AmountRow(text(Strings.string.copy_cambio_en_ingresos), money(flow.income - previous.income, currency))
                        AmountRow(text(Strings.string.copy_cambio_en_gastos), money(flow.expense - previous.expense, currency))
                        AmountRow(text(Strings.string.copy_cambio_en_flujo_neto), money(flow.net - previous.net, currency))
                    }
                    ReportSection.SAVINGS_RATE -> if (showHealth && analysis != null) SavingsRate(analysis.mix)
                    ReportSection.EXPENSE_MIX -> if (showHealth && analysis != null) ExpenseMix(analysis.mix, currency)
                    ReportSection.CATEGORIES ->
                        CategoryChart(data, currency, month, cycle, throughDay = today.toEpochDay(),
                            comparisons = analysis?.comparisons.orEmpty())
                    ReportSection.SPENDING_REDUCTION -> {
                        val summary = remember(data, cycle, month, today, currency) {
                            data.reductionSummary(cycle, month, today, currency)
                        }
                        ReductionPanel(summary, reductionSession, assistantConfigured, online, onConfigureAssistant)
                    }
                    ReportSection.INSIGHTS -> {
                        val small = analysis?.smallExpenses?.takeIf { showSmallExpenses }
                        if (small != null || suggestions.isNotEmpty()) {
                            SpendingInsights(data, small, threshold, currency, window.endExclusive <= today, suggestions, onSuggest)
                        }
                    }
                }
            }
        }
        OutlinedButton(onClick = onEditSections) { Text(text(Strings.string.copy_editar_secciones)) }
    }
    if (choosingMonth) MonthPicker(month, currentMonth, onDismiss = { choosingMonth = false }) {
        period = it.toString()
        choosingMonth = false
    }
}
