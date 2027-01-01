package com.saldoclaro.accounts

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.KeyboardArrowLeft
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.List
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.saldoclaro.domain.model.*
import com.saldoclaro.domain.rules.*
import com.saldoclaro.ui.*
import com.saldoclaro.ui.R as Strings
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.temporal.TemporalAdjusters
import java.time.temporal.WeekFields
import kotlin.math.absoluteValue

private enum class BalancePeriod(val label: Int) {
    WEEK(Strings.string.repeat_unit_week), MONTH(Strings.string.repeat_unit_month),
    YEAR(Strings.string.repeat_unit_year), ALL(Strings.string.account_overview_all),
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AccountOverview(
    data: FinanceSnapshot, account: Account, cycle: MonthCycle, today: LocalDate,
    onClose: () -> Unit, onEdit: () -> Unit, onAddMovement: () -> Unit,
    /** Only for loans: true records money lent or paid to the person, false money received from them. */
    onAddLoanMovement: (Boolean) -> Unit,
) {
    val text = uiStrings()
    var period by rememberSaveable(account.id) { mutableStateOf(BalancePeriod.MONTH) }
    var offset by rememberSaveable(account.id) { mutableIntStateOf(0) }
    var showMovements by rememberSaveable(account.id) { mutableStateOf(false) }
    val day = today.toEpochDay()
    val history = remember(data, account, day) { data.accountHistory(account, day) }
    val weekStart = WeekFields.of(text.locale).firstDayOfWeek
    val window = when (period) {
        BalancePeriod.WEEK -> {
            val start = today.with(TemporalAdjusters.previousOrSame(weekStart)).plusWeeks(offset.toLong())
            DateWindow(start, start.plusWeeks(1))
        }
        BalancePeriod.MONTH -> cycle.window(cycle.monthContaining(today).plusMonths(offset.toLong()))
        BalancePeriod.YEAR -> {
            val start = today.withDayOfYear(1).plusYears(offset.toLong())
            DateWindow(start, start.plusYears(1))
        }
        BalancePeriod.ALL -> DateWindow(history.firstDay?.let(LocalDate::ofEpochDay) ?: today, today.plusDays(1))
    }
    val end = minOf(window.end, today)
    val startDay = window.start.toEpochDay()
    val endDay = end.toEpochDay()
    val points = remember(history, startDay, endDay) { history.balances(startDay, endDay) }
    val change = points.last().minor - points.first().minor
    val date = remember(text.locale) { DateTimeFormatter.ofPattern("d MMM yyyy", text.locale) }
    val range = if (window.start == end) date.format(end) else "${date.format(window.start)} – ${date.format(end)}"

    ModalBottomSheet(onDismissRequest = onClose, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        LazyColumn(
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onClose) { Icon(Icons.Default.Close, text(Strings.string.account_overview_close)) }
                    Spacer(Modifier.weight(1f))
                    IconButton(onClick = onEdit) { Icon(Icons.Default.Edit, text(Strings.string.copy_editar_cuenta)) }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    FinanceIcon(account.icon ?: account.type.defaultIcon, account.iconColor, size = 44.dp)
                    Text(account.name, style = MaterialTheme.typography.headlineSmall)
                }
            }
            data.creditCardStatement(account, today)?.let { statement ->
                item { CreditCardSummary(statement, account.currency) }
            }
            savingsGoal(account, data.balanceAt(account, day), today)?.let { goal ->
                item { SavingsGoalProgress(goal, account.currency) }
            }
            if (account.isLoan && !account.archived) item {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { onAddLoanMovement(true) }, modifier = Modifier.weight(1f)) {
                        Text(text(Strings.string.loan_lend))
                    }
                    OutlinedButton(onClick = { onAddLoanMovement(false) }, modifier = Modifier.weight(1f)) {
                        Text(text(Strings.string.loan_receive))
                    }
                }
            }
            item {
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                    BalancePeriod.entries.forEachIndexed { index, option ->
                        SegmentedButton(
                            selected = period == option,
                            onClick = {
                                period = option
                                offset = 0
                            },
                            shape = SegmentedButtonDefaults.itemShape(index, BalancePeriod.entries.size),
                            icon = {},
                            label = { Text(text(option.label), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        )
                    }
                }
            }
            item {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        val last = points.last().minor
                        if (account.isLoan) {
                            Text(text(if (last < 0L) Strings.string.loan_i_owe else Strings.string.loan_owes_me),
                                style = MaterialTheme.typography.labelLarge)
                        }
                        Text(money(if (account.isLoan) last.absoluteValue else last, account.currency),
                            style = MaterialTheme.typography.headlineSmall)
                        Text(
                            text(Strings.string.account_overview_change, signedMoney(change, account.currency)),
                            color = when {
                                change > 0L -> MaterialTheme.incomeColor
                                change < 0L -> MaterialTheme.expenseColor
                                else -> MaterialTheme.colorScheme.onSurfaceVariant
                            },
                        )
                        Text(range, style = MaterialTheme.typography.bodySmall)
                    }
                    if (period != BalancePeriod.ALL) {
                        IconButton(onClick = { offset-- }, enabled = history.firstDay?.let { it < startDay } == true) {
                            Icon(Icons.Default.KeyboardArrowLeft, text(Strings.string.movement_previous_period))
                        }
                        IconButton(onClick = { offset++ }, enabled = offset < 0) {
                            Icon(Icons.Default.KeyboardArrowRight, text(Strings.string.movement_next_period))
                        }
                    }
                }
            }
            item {
                BalanceChart(points, window.start, end, account.currency)
            }
            item {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = { showMovements = !showMovements }) {
                        Icon(Icons.Default.List, null)
                        Spacer(Modifier.width(6.dp))
                        Text(text(if (showMovements) Strings.string.account_overview_hide_movements else Strings.string.copy_movimientos))
                    }
                    if (!account.archived) {
                        IconButton(onClick = onAddMovement) {
                            Icon(Icons.Default.Add, text(Strings.string.copy_registrar_movimiento))
                        }
                    }
                }
            }
            if (showMovements) {
                val movements = history.movements.filter { it.day in startDay..endDay }
                if (movements.isEmpty()) item { Text(text(Strings.string.account_overview_no_movements)) }
                items(movements, key = { it.id }) { movement ->
                    val delta = when {
                        movement.destinationId == account.id -> movement.receivedMinor ?: 0L
                        movement.type == MovementType.INCOME -> movement.amountMinor
                        else -> -movement.amountMinor
                    }
                    val title = movement.note.ifBlank {
                        data.categoryById[movement.category]?.name ?: text.label(movement.type)
                    }
                    ListItem(
                        headlineContent = { Text(title) },
                        supportingContent = { Text(date.format(LocalDate.ofEpochDay(movement.day))) },
                        trailingContent = { Text(signedMoney(delta, account.currency)) },
                        colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                    )
                }
            }
        }
    }
}

@Composable
private fun signedMoney(amount: Long, currency: CurrencyCode): String =
    if (amount > 0) "+${money(amount, currency)}" else money(amount, currency)

@Composable
private fun BalanceChart(points: List<AccountBalancePoint>, start: LocalDate, end: LocalDate, currency: CurrencyCode) {
    val text = uiStrings()
    val positive = MaterialTheme.colorScheme.primary
    val negative = MaterialTheme.expenseColor
    val grid = MaterialTheme.colorScheme.outlineVariant
    val chartLabel = text(Strings.string.account_overview_chart)
    val bottom = minOf(0L, points.minOf(AccountBalancePoint::minor))
    val top = maxOf(0L, points.maxOf(AccountBalancePoint::minor))
    val minimum = money(bottom, currency)
    val maximum = money(top, currency)
    val label = remember(text.locale) { DateTimeFormatter.ofPattern("d MMM", text.locale) }

    val chartHeight = 116.dp
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Column(
            Modifier.widthIn(max = 120.dp).height(chartHeight),
            verticalArrangement = if (top == bottom) Arrangement.Center else Arrangement.SpaceBetween,
            horizontalAlignment = Alignment.End,
        ) {
            Text(maximum, style = MaterialTheme.typography.labelSmall)
            if (top != bottom) Text(minimum, style = MaterialTheme.typography.labelSmall)
        }
        Canvas(Modifier.weight(1f).height(chartHeight).semantics { contentDescription = chartLabel }) {
            val inset = 5.dp.toPx()
            val range = (top.toDouble() - bottom).coerceAtLeast(1.0)
            val span = points.last().day - points.first().day
            fun y(value: Long): Float = if (top == bottom) size.height / 2f else
                inset + (size.height - 2 * inset) * ((top.toDouble() - value) / range).toFloat()
            fun position(point: AccountBalancePoint) =
                Offset(inset + (size.width - 2 * inset) * ((point.day - points.first().day).toFloat() / span), y(point.minor))
            val zero = y(0)
            drawLine(grid, Offset(0f, zero), Offset(size.width, zero), 1.dp.toPx())

            fun segment(a: Offset, b: Offset, positiveSide: Boolean) {
                val color = if (positiveSide) positive else negative
                if (a.y != zero || b.y != zero) {
                    val area = Path().apply {
                        moveTo(a.x, zero)
                        lineTo(a.x, a.y)
                        lineTo(b.x, b.y)
                        lineTo(b.x, zero)
                        close()
                    }
                    drawPath(area, Brush.verticalGradient(
                        if (positiveSide) listOf(color.copy(alpha = 0.22f), color.copy(alpha = 0.02f))
                        else listOf(color.copy(alpha = 0.02f), color.copy(alpha = 0.22f)),
                        startY = if (positiveSide) 0f else zero,
                        endY = if (positiveSide) zero.coerceAtLeast(1f) else size.height,
                    ))
                }
                drawLine(color, a, b, 2.dp.toPx())
            }

            for (index in 1 until points.size) {
                val a = position(points[index - 1])
                val b = position(points[index])
                if ((a.y < zero && b.y > zero) || (a.y > zero && b.y < zero)) {
                    val crossing = Offset(a.x + (b.x - a.x) * ((zero - a.y) / (b.y - a.y)), zero)
                    segment(a, crossing, a.y < zero)
                    segment(crossing, b, b.y < zero)
                } else {
                    segment(a, b, a.y <= zero && b.y <= zero)
                }
            }
        }
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label.format(start), style = MaterialTheme.typography.labelSmall)
        if (start != end) Text(label.format(end), style = MaterialTheme.typography.labelSmall)
    }
}
