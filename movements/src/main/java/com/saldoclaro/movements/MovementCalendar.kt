package com.saldoclaro.movements

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.saldoclaro.domain.model.*
import com.saldoclaro.domain.rules.*
import com.saldoclaro.ui.*
import com.saldoclaro.ui.R as Strings
import android.icu.text.CompactDecimalFormat
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.time.format.TextStyle
import java.util.Locale

@Composable
internal fun MovementCalendar(
    weeks: List<List<LocalDate>>, window: DateWindow, data: FinanceSnapshot,
    grouped: Map<Long, List<Movement>>, preferredCurrency: CurrencyCode,
    showAdjacentDays: Boolean, onDay: (LocalDate) -> Unit,
) {
    val text = uiStrings()
    val currencies = remember(data.accounts, preferredCurrency) {
        (listOf(preferredCurrency) + data.accounts.map(Account::currency)).distinct()
    }
    var chosen by rememberSaveable(preferredCurrency) { mutableStateOf(preferredCurrency) }
    val currency = chosen.takeIf { it in currencies } ?: preferredCurrency
    val separators = LocalMoneyFormat.current.separators
    val compact = remember(text.locale, separators) {
        CompactDecimalFormat.getInstance(text.locale, CompactDecimalFormat.CompactStyle.SHORT).apply {
            decimalFormatSymbols = separators.numberSymbols(text.locale)
            maximumFractionDigits = 1
        }
    }
    val today = LocalDate.now()
    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
        if (currencies.size > 1) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            currencies.forEach { option ->
                FilterChip(currency == option, { chosen = option }, { Text(option.name) })
            }
        } else Text(currency.name, style = MaterialTheme.typography.labelMedium)
        Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
            weeks.firstOrNull().orEmpty().forEach { date ->
                Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                    Text(date.dayOfWeek.getDisplayName(TextStyle.NARROW_STANDALONE, text.locale),
                        style = MaterialTheme.typography.labelMedium)
                }
            }
        }
        weeks.forEach { week ->
            Row(Modifier.selectableGroup(), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                week.forEach { date ->
                    val activity = grouped[date.toEpochDay()].orEmpty()
                        .filter { data.accountById[it.accountId]?.currency == currency }
                    val flow = activity.cashFlow()
                    val inPeriod = date >= window.start && date < window.endExclusive
                    DayTile(date, today, inPeriod, flow, currency, Modifier.weight(1f), onDay,
                        enabled = inPeriod || showAdjacentDays) {
                        if (flow.income > 0) GridAmount("+" + compact.format(flow.income / 100.0), true)
                        if (flow.expense > 0) GridAmount("−" + compact.format(flow.expense / 100.0), false)
                        if (activity.any { it.type == MovementType.TRANSFER }) ActivityDot(MovementType.TRANSFER)
                    }
                }
            }
        }
    }
}

@Composable
internal fun MovementWeek(
    selected: LocalDate, firstDay: DayOfWeek, window: DateWindow, grouped: Map<Long, List<Movement>>,
    showAdjacentDays: Boolean, onDay: (LocalDate) -> Unit,
) {
    val start = selected.startOfWeek(firstDay)
    Row(Modifier.selectableGroup(), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
        for (index in 0L..6L) {
            val date = start.plusDays(index)
            val inPeriod = date >= window.start && date < window.endExclusive
            DayTile(date, selected, inPeriod, DailyFlow(), null, Modifier.weight(1f), onDay,
                enabled = inPeriod || showAdjacentDays, weekday = true) {
                val types = grouped[date.toEpochDay()].orEmpty().map(Movement::type).toSet()
                Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                    MovementType.entries.filter { it in types }.forEach { ActivityDot(it) }
                }
            }
        }
    }
}

@Composable
private fun DayTile(
    date: LocalDate, highlighted: LocalDate, inPeriod: Boolean, flow: DailyFlow, currency: CurrencyCode?,
    modifier: Modifier, onDay: (LocalDate) -> Unit, enabled: Boolean, weekday: Boolean = false,
    content: @Composable ColumnScope.() -> Unit,
) {
    val text = uiStrings()
    val colors = MaterialTheme.colorScheme
    val label = date.localizedDate(text.locale)
    val description = if (currency != null && flow != DailyFlow()) {
        text(Strings.string.movement_calendar_day_description, label, money(flow.income, currency), money(flow.expense, currency))
    } else label
    val shape = RoundedCornerShape(8.dp)
    val selected = date == highlighted
    Column(
        modifier.heightIn(min = if (weekday) 62.dp else 76.dp)
            .background(if (selected) colors.primaryContainer else if (inPeriod) colors.surfaceContainerLow
            else colors.surface, shape).border(1.dp, if (selected) colors.primary else colors.outlineVariant, shape)
            .selectable(selected, enabled = enabled, role = Role.Button, onClick = { onDay(date) })
            .semantics { contentDescription = description }
            .padding(horizontal = 2.dp, vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        val foreground = if (selected) colors.onPrimaryContainer else if (inPeriod) colors.onSurface else colors.onSurfaceVariant
        if (weekday) Text(date.dayOfWeek.getDisplayName(TextStyle.NARROW_STANDALONE, text.locale),
            style = MaterialTheme.typography.labelSmall, color = foreground)
        Text(date.dayOfMonth.toString(), style = MaterialTheme.typography.labelMedium, color = foreground)
        content()
    }
}

@Composable
private fun ActivityDot(type: MovementType) {
    val color = when (type) {
        MovementType.INCOME -> MaterialTheme.incomeColor
        MovementType.EXPENSE -> MaterialTheme.expenseColor
        MovementType.TRANSFER -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    Box(Modifier.size(4.dp).background(color, CircleShape))
}

@Composable
private fun GridAmount(value: String, income: Boolean) {
    Text(value, style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis,
        color = if (income) MaterialTheme.incomeColor else MaterialTheme.expenseColor)
}

internal fun LocalDate.localizedDate(locale: Locale): String =
    format(DateTimeFormatter.ofLocalizedDate(FormatStyle.LONG).withLocale(locale))
