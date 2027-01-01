package com.saldoclaro.budgets

import com.saldoclaro.ui.R as Strings
import com.saldoclaro.ui.uiStrings

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.saldoclaro.domain.model.*
import com.saldoclaro.domain.rules.*
import com.saldoclaro.ui.*
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale

private fun LocalDate.label(locale: Locale) = format(DateTimeFormatter.ofPattern("d MMM uuuu", locale))

@Composable
fun BudgetsScreen(
    data: FinanceSnapshot, mainCurrency: CurrencyCode, cycle: MonthCycle, recurrence: RecurringState?, smartFeatures: Set<SmartFeature>, onClose: () -> Unit,
    onSave: (Budget) -> Unit, onDelete: (Budget) -> Unit, initialBudgetId: Long? = null,
) {
    val text = uiStrings()
    var adding by rememberSaveable { mutableStateOf(false) }
    var editingId by rememberSaveable { mutableStateOf<Long?>(null) }
    var detailId by rememberSaveable(initialBudgetId) { mutableStateOf(initialBudgetId) }
    var deletingId by rememberSaveable { mutableStateOf<Long?>(null) }
    val editing = data.budgets.find { it.id == editingId }
    val detail = data.budgets.find { it.id == detailId }
    val today = LocalDate.now()
    val closeDetail = {
        if (initialBudgetId == null) detailId = null else onClose()
    }

    when {
        adding || editing != null -> {
            val close = { adding = false; editingId = null }
            BackHandler(onBack = close)
            BudgetEditor(editing, data, mainCurrency, cycle, close) {
                onSave(it)
                close()
            }
        }
        detail != null -> {
            BackHandler(onBack = closeDetail)
            key(detail.id) {
                BudgetDetail(detail, data, today, cycle, recurrence, smartFeatures, closeDetail, { editingId = detail.id }, { deletingId = detail.id })
            }
        }
        initialBudgetId != null -> Page(text(Strings.string.copy_presupuestos), onBack = onClose) {
            Text(text(Strings.string.budget_not_available))
        }
        else -> Page(text(Strings.string.copy_presupuestos), text(Strings.string.copy_elige_que_gastos_seguir_y_durante_cuanto_tiempo),
            onBack = onClose, actions = { AddAction(text(Strings.string.copy_nuevo_presupuesto)) { adding = true } }
        ) {
            if (data.budgets.isEmpty()) Panel { Text(text(Strings.string.copy_crea_un_presupuesto_para_empezar_a_seguir_tus_gastos)) }
            data.budgets.forEach { budget ->
                val window = budget.window(today, cycle = cycle)
                val progress = rememberBudgetProgress(data, budget, window, today, recurrence, smartFeatures)
                Panel {
                    PanelLink(budget.name, text(Strings.string.copy_ver_seguimiento), { detailId = budget.id })
                    Text(window.dateLabel(), style = MaterialTheme.typography.bodySmall)
                    BudgetProgressRows(budget, progress.spentToDateMinor, progress.pace)
                    progress.dailyAvailability?.let { BudgetDailyBadge(it, budget.currency) }
                }
            }
        }
    }

    data.budgets.find { it.id == deletingId }?.let { budget ->
        DeleteDialog(text(Strings.string.copy_eliminar_este_presupuesto), { deletingId = null }) {
            onDelete(budget)
            deletingId = null
            closeDetail()
        }
    }
}

@Composable
private fun BudgetProgressRows(budget: Budget, spent: Long, pace: BudgetPace?) {
    val text = uiStrings()
    val remaining = budget.limitMinor - spent
    AmountRow(text(Strings.string.copy_gastado), money(spent, budget.currency))
    AmountRow(text(Strings.string.copy_limite), money(budget.limitMinor, budget.currency))
    BudgetPaceBar(spent, budget.limitMinor, pace)
    AmountRow(
        if (remaining < 0) text(Strings.string.copy_excedido_por) else text(Strings.string.copy_disponible),
        money(kotlin.math.abs(remaining), budget.currency),
        if (remaining < 0) MaterialTheme.expenseColor else MaterialTheme.incomeColor
    )
}

@Composable
private fun BudgetDetail(
    budget: Budget, data: FinanceSnapshot, today: LocalDate, cycle: MonthCycle, recurrence: RecurringState?,
    smartFeatures: Set<SmartFeature>, onClose: () -> Unit, onEdit: () -> Unit, onDelete: () -> Unit
) {
    val text = uiStrings()
    var selectedDay by rememberSaveable(budget) { mutableStateOf<Long?>(null) }
    var choosingMonth by rememberSaveable { mutableStateOf(false) }
    var showMovements by rememberSaveable { mutableStateOf(false) }
    val current = budget.window(today, cycle = cycle)
    val reference = selectedDay?.let(LocalDate::ofEpochDay)
    val window = reference?.let { budget.window(it, cycle = cycle) } ?: current
    val previous = budget.window(window.start, offset = -1, cycle = cycle)
    val start = budget.startDay?.let(LocalDate::ofEpochDay)
    val earliestMonth = start?.let(YearMonth::from)
    val currentMonth = if (start == null) cycle.monthContaining(today) else YearMonth.from(maxOf(start, today))
    val selectedMonth = when {
        reference == null -> currentMonth
        start == null -> cycle.monthContaining(reference)
        else -> YearMonth.from(reference)
    }
    val progress = rememberBudgetProgress(data, budget, window, today, recurrence, smartFeatures)
    val expenses = progress.expenses
    Page(
        budget.name, onBack = onClose,
        actions = {
            ActionMenu(text(Strings.string.budget_options)) { close ->
                ActionMenuItem(text(Strings.string.copy_editar), close, onEdit)
                ActionMenuItem(text(Strings.string.copy_eliminar), close, onDelete)
            }
        }
    ) {
        PeriodStepper(window.dateLabel(), { choosingMonth = true },
            text(Strings.string.budget_previous_period), text(Strings.string.budget_next_period),
            onPrevious = if (previous != window && previous.start.year >= 1) {
                { selectedDay = previous.start.toEpochDay() }
            } else null,
            onNext = if (window.start < current.start) { { selectedDay = window.endExclusive.toEpochDay() } } else null,
        )
        Panel {
            BudgetProgressRows(budget, progress.spentToDateMinor, progress.pace)
            progress.dailyAvailability?.let {
                if (it.scheduledMinor > 0) {
                    AmountRow(text(Strings.string.budget_scheduled_expenses), money(it.scheduledMinor, budget.currency))
                }
                BudgetDailyBadge(it, budget.currency)
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(!showMovements, { showMovements = false }, { Text(text(Strings.string.copy_resumen)) })
            FilterChip(showMovements, { showMovements = true }, { Text(text(Strings.string.copy_movimientos)) })
        }
        if (showMovements) {
            if (expenses.isEmpty()) Text(text(Strings.string.copy_sin_gastos_para_estos_filtros_y_este_periodo))
            expenses.forEach { movement ->
                Panel {
                    AmountRow(text.movementTitle(data, movement), money(movement.amountMinor, budget.currency))
                    val account = data.accountById[movement.accountId]?.name.orEmpty()
                    Text("${LocalDate.ofEpochDay(movement.day).label(text.locale)} · $account")
                    if (movement.note.isNotBlank()) Text(movement.note)
                }
            }
        } else {
            Panel {
                Text(text(Strings.string.copy_gasto_acumulado), style = MaterialTheme.typography.titleLarge)
                BudgetChart(budget, window, expenses, today)
                val elapsed = window.elapsedDays(today)
                if (elapsed > 0) AmountRow(text(Strings.string.copy_promedio_diario), money(progress.spentToDateMinor / elapsed, budget.currency))
            }
            Panel {
                Text(text(Strings.string.copy_alcance), style = MaterialTheme.typography.titleMedium)
                Text(if (budget.accountIds.isEmpty()) text(Strings.string.all_accounts_currency, budget.currency.name)
                    else data.accounts.filter { it.id.toString() in budget.accountIds }.joinToString { it.name })
                Text(if (budget.coversAllExpenses) text(Strings.string.copy_todos_los_gastos)
                    else budgetCategorySummary(data, budget.categoryIds, budget.directCategoryIds))
            }
        }
    }
    if (choosingMonth) MonthPicker(selectedMonth, currentMonth, { choosingMonth = false },
        first = earliestMonth, last = currentMonth, currentLabel = text(Strings.string.budget_current_period)) { month ->
        selectedDay = if (month == currentMonth) null else budget.referenceInMonth(month, today, cycle).toEpochDay()
        choosingMonth = false
    }
}

@Composable
private fun BudgetChart(budget: Budget, window: BudgetWindow, expenses: List<Movement>, today: LocalDate) {
    val text = uiStrings()
    val grid = MaterialTheme.colorScheme.outlineVariant
    val limitColor = MaterialTheme.colorScheme.onSurfaceVariant
    val spendingColor = MaterialTheme.colorScheme.primary
    val byDay = expenses.groupBy(Movement::day).toSortedMap().mapValues { it.value.sumOf(Movement::amountMinor) }
    val high = maxOf(budget.limitMinor, byDay.values.sum()).toDouble() * 1.12
    val start = window.start.toEpochDay()
    val lastDay = maxOf(today.toEpochDay(), byDay.keys.lastOrNull() ?: start - 1)
    val elapsed = (lastDay - start + 1).coerceIn(0, window.totalDays)
    Canvas(Modifier.fillMaxWidth().height(145.dp).semantics {
        contentDescription = text(Strings.string.copy_gasto_acumulado_y_linea_de_limite_del_presupuesto)
    }) {
        fun y(amount: Long): Float = size.height * (1 - amount / high).toFloat()
        fun x(day: Long): Float = size.width * (day.toDouble() / window.totalDays).toFloat()
        repeat(4) { line ->
            val level = size.height * line / 3
            drawLine(grid, Offset(0f, level), Offset(size.width, level))
        }
        val limitY = y(budget.limitMinor)
        drawLine(limitColor, Offset(0f, limitY), Offset(size.width, limitY),
            strokeWidth = 1.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(8.dp.toPx(), 5.dp.toPx())))
        var running = 0L
        var lastX = 0f
        byDay.forEach { (day, amount) ->
            val nextX = x(day - start + 1)
            drawLine(spendingColor, Offset(lastX, y(running)), Offset(nextX, y(running)), 3.dp.toPx())
            drawLine(spendingColor, Offset(nextX, y(running)), Offset(nextX, y(running + amount)), 3.dp.toPx())
            running += amount
            lastX = nextX
        }
        if (elapsed > 0) {
            drawLine(spendingColor, Offset(lastX, y(running)), Offset(x(elapsed), y(running)), 3.dp.toPx())
        }
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(window.start.label(text.locale), style = MaterialTheme.typography.labelSmall)
        Text(window.end.label(text.locale), style = MaterialTheme.typography.labelSmall)
    }
    Text(text(Strings.string.budget_limit_value, money(budget.limitMinor, budget.currency)), color = limitColor, style = MaterialTheme.typography.bodySmall)
}

@Composable
private fun BudgetEditor(
    budget: Budget?, data: FinanceSnapshot, mainCurrency: CurrencyCode, cycle: MonthCycle, onClose: () -> Unit, onSave: (Budget) -> Unit
) {
    val text = uiStrings()
    var name by rememberSaveable { mutableStateOf(budget?.name.orEmpty()) }
    var currency by rememberSaveable { mutableStateOf(budget?.currency ?: mainCurrency) }
    var limit by rememberSaveable { mutableStateOf(budget?.let { amountInput(it.limitMinor) }.orEmpty()) }
    var unit by rememberSaveable { mutableStateOf(budget?.unit ?: BudgetUnit.MONTH) }
    var interval by rememberSaveable { mutableStateOf((budget?.interval ?: 1).toString()) }
    var startDay by rememberSaveable { mutableStateOf(budget?.startDay) }
    var accounts by rememberSaveable { mutableStateOf(ArrayList(budget?.accountIds.orEmpty())) }
    var categories by rememberSaveable { mutableStateOf(ArrayList(budget?.categoryIds.orEmpty())) }
    var directCategories by rememberSaveable { mutableStateOf(ArrayList(budget?.directCategoryIds.orEmpty())) }
    var choosingAccounts by rememberSaveable { mutableStateOf(false) }
    var choosingCategories by rememberSaveable { mutableStateOf(false) }
    val customCategories = categories.isNotEmpty() || directCategories.isNotEmpty()
    val minor = parseMinor(limit)?.takeIf { it > 0 }
    val count = interval.toIntOrNull()?.takeIf { it in 1..24 }
    var choosingDate by rememberSaveable { mutableStateOf(false) }
    val today = LocalDate.now()
    val date = startDay?.let(LocalDate::ofEpochDay) ?: cycle.window(cycle.monthContaining(today)).start
    val usesDefaultMonth = startDay == null && unit == BudgetUnit.MONTH && count == 1
    val title = if (budget == null) text(Strings.string.copy_nuevo_presupuesto) else text(Strings.string.copy_editar_presupuesto)
    val valid = name.isNotBlank() && name.trim().length <= 50 && minor != null && count != null
    Page(toolbar = {
        FormHeader(title, onClose, enabled = valid, backLabel = text(Strings.string.copy_cancelar), onConfirm = {
            val periodCount = requireNotNull(count)
            val start = startDay ?: date.toEpochDay().takeUnless { unit == BudgetUnit.MONTH && periodCount == 1 }
            onSave(Budget(budget?.id ?: 0L, name, currency, requireNotNull(minor),
                accounts.toSet(), categories.toSet(), start, periodCount, unit, directCategories.toSet()))
        })
    }) {
        OutlinedTextField(name, { name = it }, Modifier.fillMaxWidth(), label = { Text(text(Strings.string.copy_nombre)) }, singleLine = true)
        Picker(text(Strings.string.copy_moneda), CurrencyCode.entries, currency, CurrencyCode::name) { selected ->
            if (currency != selected) {
                currency = selected
                accounts = arrayListOf()
            }
        }
        MoneyField(text(Strings.string.budget_limit_value, currency.name), limit, { limit = it })
        val accountSummary = when (accounts.size) {
            0 -> text(Strings.string.all_accounts_currency, currency.name)
            1 -> data.accountById[accounts.single().toLongOrNull()]?.name.orEmpty()
            else -> text(Strings.string.budget_account_count, accounts.size)
        }
        SelectField(text(Strings.string.copy_cuentas), accountSummary) { choosingAccounts = true }
        Picker(text(Strings.string.copy_categorias), listOf(false, true), customCategories, {
            text(if (it) Strings.string.budget_custom_categories else Strings.string.copy_todos_los_gastos)
        }) { custom ->
            if (custom) choosingCategories = true
            else {
                categories = arrayListOf()
                directCategories = arrayListOf()
            }
        }
        if (customCategories) Text(budgetCategorySummary(data, categories, directCategories),
            color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall,
            maxLines = 2, overflow = TextOverflow.Ellipsis)
        Panel {
            Text(text(Strings.string.copy_periodo), style = MaterialTheme.typography.titleMedium)
            OutlinedTextField(interval, { interval = it.filter(Char::isDigit).take(2) }, Modifier.fillMaxWidth(),
                label = { Text(text(Strings.string.copy_cada_cuantos_1_a_24)) }, isError = count == null, singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
            Picker(text(Strings.string.copy_unidad), BudgetUnit.entries, unit, text::label) { unit = it }
            OutlinedButton(onClick = { choosingDate = true }) {
                Text(text(Strings.string.start_date,
                    if (usesDefaultMonth) text(Strings.string.month_cycle) else date.label(text.locale)))
            }
            if (startDay != null && unit == BudgetUnit.MONTH && count == 1) {
                TextButton(onClick = { startDay = null }) { Text(text(Strings.string.budget_use_month_cycle)) }
            }
        }
    }
    if (choosingAccounts) BudgetAccountSheet(data, currency, accounts, { choosingAccounts = false }) {
        accounts = it
        choosingAccounts = false
    }
    if (choosingCategories) BudgetCategorySheet(data, categories, directCategories, { choosingCategories = false }) { branches, direct ->
        categories = branches
        directCategories = direct
        choosingCategories = false
    }
    if (choosingDate) DateSelectDialog(date.toEpochDay(), { choosingDate = false }, text(Strings.string.copy_inicio_del_presupuesto)) {
        startDay = it
        choosingDate = false
    }
}

@Composable
private fun budgetCategorySummary(data: FinanceSnapshot, branches: Collection<String>, direct: Collection<String>): String {
    val text = uiStrings()
    fun path(id: String) = data.categoryPath(id).joinToString(" › ") { it.name }
    return (branches.map(::path) + direct.map { text(Strings.string.budget_direct_category, path(it)) })
        .filter(String::isNotBlank).sorted().joinToString(" · ")
}
