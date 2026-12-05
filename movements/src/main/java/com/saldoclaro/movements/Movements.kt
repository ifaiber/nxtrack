package com.saldoclaro.movements

import com.saldoclaro.ui.R as Strings
import com.saldoclaro.ui.uiStrings

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalWindowInfo
import kotlinx.coroutines.flow.first
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.saldoclaro.core.*
import com.saldoclaro.ui.*
import java.time.LocalDate
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.temporal.WeekFields
import java.util.Locale

private fun shortDate(locale: Locale) = DateTimeFormatter.ofPattern("EEE d MMM", locale)
private fun timeFormat(locale: Locale) = DateTimeFormatter.ofPattern("h:mm a", locale)

@Composable
fun MovementsScreen(
    data: FinanceSnapshot,
    cycle: MonthCycle,
    view: MovementView,
    preferredCurrency: CurrencyCode,
    selectedDay: Long?,
    onSelectDay: (Long?) -> Unit,
    onSave: (Movement, SeriesScope, () -> Unit) -> Unit,
    onDelete: (Movement, SeriesScope, () -> Unit) -> Unit,
    pendingCount: Int,
    onRecurrences: () -> Unit,
    onAdd: () -> Unit,
    saving: Boolean,
) {
    val text = uiStrings()
    val focus = LocalFocusManager.current
    var query by rememberSaveable { mutableStateOf("") }
    var period by rememberSaveable { mutableStateOf(MovementPeriod.MONTH) }
    val today = LocalDate.now()
    var periodDay by rememberSaveable { mutableLongStateOf(today.toEpochDay()) }
    var customStart by rememberSaveable { mutableStateOf<Long?>(null) }
    var customEnd by rememberSaveable { mutableStateOf<Long?>(null) }
    var categoryId by rememberSaveable { mutableStateOf<String?>(null) }
    var choosingPeriod by rememberSaveable { mutableStateOf(false) }
    var choosingCategory by rememberSaveable { mutableStateOf(false) }
    var editingId by rememberSaveable { mutableStateOf<Long?>(null) }
    var deletingId by rememberSaveable { mutableStateOf<Long?>(null) }
    var editScope by rememberSaveable { mutableStateOf<SeriesScope?>(null) }
    val anchor = LocalDate.ofEpochDay(periodDay)
    val custom = customStart?.let { start ->
        customEnd?.let { end -> DateWindow(LocalDate.ofEpochDay(start), LocalDate.ofEpochDay(end + 1)) }
    }
    val firstDay = WeekFields.of(text.locale).firstDayOfWeek
    val window = period.window(anchor, cycle, firstDay, custom)
    val calendarWindow = window?.takeIf { view == MovementView.CALENDAR && it.totalDays <= 42 }
    val activeDate = selectedDay?.let(LocalDate::ofEpochDay)
        ?.takeIf { date -> calendarWindow?.let { date >= it.start && date < it.endExclusive } == true }
    val weeks = remember(calendarWindow, firstDay) { calendarWindow?.calendarWeeks(firstDay).orEmpty() }
    val showAdjacentDays = calendarWindow != null && period == MovementPeriod.MONTH
    val displayWindow = if (showAdjacentDays) {
        DateWindow(weeks.first().first(), weeks.last().last().plusDays(1))
    } else window
    val category = categoryId?.let(data.categoryById::get)
    val matches = remember(data, displayWindow, category?.id, query, text) {
        data.filterMovements(displayWindow, category?.id, query) { text.movementTitle(data, it) }
    }
    val visible = remember(matches) { matches.groupBy(Movement::day) }
    val summarized = remember(activeDate, matches, visible, window, displayWindow) {
        when {
            activeDate != null -> visible[activeDate.toEpochDay()].orEmpty()
            window != null && window != displayWindow -> {
                val periodDays = window.start.toEpochDay() until window.endExclusive.toEpochDay()
                matches.filter { it.day in periodDays }
            }
            else -> matches
        }
    }
    val totals = remember(summarized, data.accountById) {
        summarized.groupBy { data.accountById[it.accountId]?.currency }.mapValues { it.value.cashFlow() }
    }
    val filtering = query.isNotBlank() || category != null
    fun selectDay(date: LocalDate) {
        if (showAdjacentDays) periodDay = date.toEpochDay()
        onSelectDay(date.toEpochDay())
    }
    val onBack: (() -> Unit)? = if (activeDate != null) ({ onSelectDay(null) }) else null
    BackHandler(enabled = activeDate != null) { onSelectDay(null) }
    ListPage(activeDate?.localizedDate(text.locale) ?: text(Strings.string.copy_movimientos),
        if (calendarWindow == null) text(Strings.string.copy_historial_por_dia) else "",
        onBack = onBack,
        actions = {
            val recurringLabel = text(Strings.string.copy_movimientos_recurrentes)
            val label = if (pendingCount > 0) "$recurringLabel · ${text(Strings.string.pending_count, pendingCount)}"
                else recurringLabel
            RecurringAction(label, pendingCount, onRecurrences)
            AddAction(text(Strings.string.copy_registrar_movimiento), onClick = onAdd)
        },
    ) {
        if (activeDate == null) item {
            OutlinedTextField(query, { query = it }, Modifier.fillMaxWidth(),
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                trailingIcon = {
                    if (query.isNotEmpty()) IconButton(onClick = { query = "" }) {
                        Icon(Icons.Default.Close, contentDescription = text(Strings.string.movement_clear_search))
                    }
                },
                label = { Text(text(Strings.string.movement_search)) }, singleLine = true)
            MovementPeriodBar(
                period = period,
                label = movementPeriodLabel(period, anchor, cycle, window),
                category = category?.name,
                onPeriods = {
                    focus.clearFocus()
                    choosingPeriod = true
                },
                onStep = {
                    periodDay = period.step(anchor, cycle, it).toEpochDay()
                    onSelectDay(null)
                },
                onCategories = {
                    focus.clearFocus()
                    choosingCategory = true
                },
                onClearCategory = { categoryId = null },
            )
        } else if (calendarWindow != null) item {
            MovementWeek(activeDate, firstDay, calendarWindow, visible, showAdjacentDays, ::selectDay)
        }
        if (totals.isNotEmpty()) item {
            Panel {
                totals.forEach { (currency, total) ->
                    if (currency != null) {
                        AmountRow(text(Strings.string.copy_ingresos), money(total.income, currency), MaterialTheme.incomeColor)
                        AmountRow(text(Strings.string.copy_gastos), money(total.expense, currency), MaterialTheme.expenseColor)
                        AmountRow(text(Strings.string.copy_flujo_neto), money(total.net, currency))
                    }
                }
            }
        }
        if (calendarWindow != null && activeDate == null) {
            item {
                MovementCalendar(weeks, calendarWindow, data, visible, preferredCurrency, showAdjacentDays, ::selectDay)
            }
            if (filtering && summarized.isEmpty()) item {
                Text(text(Strings.string.copy_no_hay_resultados_para_esa_busqueda))
            }
        } else {
            if (summarized.isEmpty()) item {
                Text(text(when {
                    filtering -> Strings.string.copy_no_hay_resultados_para_esa_busqueda
                    activeDate != null -> Strings.string.movement_calendar_empty_day
                    else -> Strings.string.movement_empty_period
                }))
            }
            val days = if (activeDate == null) visible else visible.filterKeys { it == activeDate.toEpochDay() }
            days.forEach { (day, movements) ->
                if (activeDate == null) item(key = "day-$day") {
                    Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                        HorizontalDivider()
                        Text(LocalDate.ofEpochDay(day).format(shortDate(text.locale)).replaceFirstChar { it.uppercase() },
                            style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
                    }
                }
                items(movements, key = Movement::id) { movement ->
                    MovementRow(data, movement, { editingId = movement.id }, { deletingId = movement.id })
                }
            }
        }
    }
    if (choosingPeriod) MovementPeriodSheet(period, today, cycle, firstDay, custom,
        onClose = { choosingPeriod = false }) { selected, range ->
        if (range != null) {
            customStart = range.start.toEpochDay()
            customEnd = range.end.toEpochDay()
        }
        period = selected
        periodDay = today.toEpochDay()
        onSelectDay(null)
        choosingPeriod = false
    }
    if (choosingCategory) MovementCategorySheet(data, category?.id,
        onClose = { choosingCategory = false }) {
        categoryId = it
        choosingCategory = false
    }
    data.movements.find { it.id == editingId }?.let { movement ->
        val close = {
            editingId = null
            editScope = null
        }
        val scope = editScope ?: SeriesScope.SINGLE.takeIf { movement.occurrence == null }
        if (scope == null) {
            SeriesScopeDialog(deleting = false, saving = false, onClose = close) { editScope = it }
        } else {
            MovementEditor(data, movement, onClose = close, saving = saving) {
                onSave(it, scope, close)
            }
        }
    }
    data.movements.find { it.id == deletingId }?.let { movement ->
        val close = { deletingId = null }
        if (movement.occurrence != null) {
            SeriesScopeDialog(deleting = true, saving = saving, onClose = close) { onDelete(movement, it, close) }
        } else {
            DeleteDialog(text(Strings.string.copy_eliminar_este_movimiento), { if (!saving) close() }) {
                onDelete(movement, SeriesScope.SINGLE, close)
            }
        }
    }
}

@Composable
private fun SeriesScopeDialog(
    deleting: Boolean, saving: Boolean, onClose: () -> Unit, onSelect: (SeriesScope) -> Unit
) {
    val text = uiStrings()
    AlertDialog(
        onDismissRequest = { if (!saving) onClose() },
        title = { Text(text(if (deleting) Strings.string.series_delete else Strings.string.series_edit)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(text(if (deleting) Strings.string.series_delete_details else Strings.string.series_edit_details))
                OutlinedButton(
                    onClick = { onSelect(SeriesScope.SINGLE) },
                    enabled = !saving,
                    modifier = Modifier.fillMaxWidth()
                ) { Text(text(Strings.string.series_single)) }
                Button(
                    onClick = { onSelect(SeriesScope.THIS_AND_FUTURE) },
                    enabled = !saving,
                    modifier = Modifier.fillMaxWidth()
                ) { Text(text(Strings.string.series_future)) }
            }
        },
        confirmButton = { TextButton(onClick = onClose, enabled = !saving) { Text(text(Strings.string.copy_cancelar)) } }
    )
}

@Composable
private fun MovementRow(data: FinanceSnapshot, movement: Movement, onEdit: () -> Unit, onDelete: () -> Unit) {
    val text = uiStrings()
    val source = data.accountById[movement.accountId] ?: return
    val destination = data.accountById[movement.destinationId]
    val destinationName = text.transferDestinationName(data, movement)
    val style = when (movement.type) {
        MovementType.EXPENSE -> "−" to MaterialTheme.expenseColor
        MovementType.INCOME -> "+" to MaterialTheme.incomeColor
        MovementType.TRANSFER -> "" to MaterialTheme.colorScheme.onSurface
    }
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onEdit).padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically
    ) {
        val mark = data.categoryById[movement.subcategory] ?: data.categoryById[movement.category]
        if (mark != null) FinanceIcon(mark.icon, mark.iconColor)
        else FinanceIcon(source.icon ?: source.type.defaultIcon, source.iconColor)
        Column(Modifier.weight(1f)) {
            Text(text.movementTitle(data, movement), style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            val subcategory = data.categoryPath(movement.subcategory).drop(1).joinToString(" › ") { it.name }.ifBlank { null }
            val accountLine = source.name + (destinationName?.let { " → $it" } ?: "")
            Text(listOfNotNull(subcategory, accountLine).joinToString(" · "),
                color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
            if (movement.note.isNotBlank()) Text(movement.note, style = MaterialTheme.typography.bodySmall)
        }
        Column(horizontalAlignment = Alignment.End) {
            Text(style.first + money(movement.amountMinor, source.currency),
                color = style.second, style = MaterialTheme.typography.labelLarge)
            if (destination != null && source.currency != destination.currency && movement.receivedMinor != null) {
                Text(money(requireNotNull(movement.receivedMinor), destination.currency),
                    style = MaterialTheme.typography.labelSmall)
            }
            movement.minuteOfDay?.let {
                Text(LocalTime.of(it / 60, it % 60).format(timeFormat(text.locale)), style = MaterialTheme.typography.labelSmall)
            }
        }
        ActionMenu(text(Strings.string.copy_opciones_del_movimiento)) { close ->
            ActionMenuItem(text(Strings.string.copy_editar), close, onEdit)
            ActionMenuItem(text(Strings.string.copy_eliminar), close, onDelete)
        }
    }
}

@Composable
private fun CategoryChoices(
    options: List<Category>,
    selectedId: String?,
    onSelect: (String) -> Unit,
) {
    val firstVisible = (options.indexOfFirst { it.id == selectedId } - 1).coerceAtLeast(0)
    LazyRow(
        state = rememberLazyListState(initialFirstVisibleItemIndex = firstVisible),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items(options, key = Category::id) { option ->
            FilterChip(
                selected = selectedId == option.id,
                onClick = { onSelect(option.id) },
                label = { Text(option.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                leadingIcon = { FinanceIcon(option.icon, option.iconColor, size = 22.dp) },
                modifier = Modifier.widthIn(max = 260.dp),
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MovementEditor(
    data: FinanceSnapshot, original: Movement? = null, onClose: () -> Unit,
    title: String = if (original == null) uiStrings()(Strings.string.copy_registrar_movimiento) else uiStrings()(Strings.string.copy_editar_movimiento),
    saveLabel: String = uiStrings()(Strings.string.copy_guardar_movimiento), initialRepeat: RepeatSettings? = null,
    onSaveRepeating: ((Movement, RepeatSettings) -> Unit)? = null,
    saving: Boolean = false,
    focusAmount: Boolean = false,
    scheduleOnly: Boolean = false,
    initialDay: Long? = null,
    initialAccountId: Long? = null,
    sourceCurrency: CurrencyCode? = null,
    onSave: (Movement) -> Unit
) {
    val text = uiStrings()
    val focus = LocalFocusManager.current
    var repeat by rememberSaveable { mutableStateOf(initialRepeat != null) }
    var mode by rememberSaveable { mutableStateOf(initialRepeat?.mode ?: RecurrenceMode.MANUAL) }
    var variableSelected by rememberSaveable { mutableStateOf(initialRepeat?.variableAmount == true) }
    val previousFrequency = initialRepeat?.frequency ?: RepeatFrequency.MONTHLY
    var frequency by rememberSaveable {
        mutableStateOf(if (previousFrequency == RepeatFrequency.EVERY_TWO_WEEKS) RepeatFrequency.WEEKLY else previousFrequency)
    }
    var intervalText by rememberSaveable {
        val count = initialRepeat?.interval ?: 1
        mutableStateOf((if (previousFrequency == RepeatFrequency.EVERY_TWO_WEEKS) count * 2 else count).toString())
    }
    var firstDay by rememberSaveable { mutableStateOf(initialRepeat?.firstDay) }
    var remaining by rememberSaveable { mutableStateOf(initialRepeat?.remaining) }
    var endDay by rememberSaveable { mutableStateOf(initialRepeat?.endDay) }
    var choosingEnd by rememberSaveable { mutableStateOf(false) }
    var choosingFirstDay by rememberSaveable { mutableStateOf(false) }
    val accounts = data.accounts
    var type by rememberSaveable(original?.id) { mutableStateOf(original?.type ?: MovementType.EXPENSE) }
    var sourceId by rememberSaveable(original?.id) {
        mutableStateOf(original?.accountId ?: initialAccountId ?: accounts.firstOrNull { !it.archived }?.id)
    }
    var destinationId by rememberSaveable(original?.id) { mutableStateOf(original?.destinationId) }
    var external by rememberSaveable(original?.id) { mutableStateOf(original?.isExternalTransfer == true) }
    var recipient by rememberSaveable(original?.id) { mutableStateOf(original?.externalRecipient.orEmpty()) }
    var category by rememberSaveable(original?.id) { mutableStateOf(original?.category) }
    var subcategory by rememberSaveable(original?.id) { mutableStateOf(original?.subcategory) }
    var amount by rememberSaveable(original?.id) { mutableStateOf(original?.amountMinor?.takeIf { it > 0 }?.let(::amountInput).orEmpty()) }
    var received by rememberSaveable(original?.id) { mutableStateOf(original?.receivedMinor?.takeIf { it > 0 }?.let(::amountInput).orEmpty()) }
    var note by rememberSaveable(original?.id) { mutableStateOf(original?.note.orEmpty()) }
    var day by rememberSaveable(original?.id) { mutableLongStateOf(original?.day ?: initialDay ?: today()) }
    var minute by rememberSaveable(original?.id) {
        mutableStateOf(if (original == null) LocalTime.now().let { it.hour * 60 + it.minute } else original.minuteOfDay)
    }

    val sourceOptions = accounts.filter {
        (sourceCurrency == null || it.currency == sourceCurrency) &&
            (!it.archived || original?.id != 0L && it.id == original?.accountId)
    }
    val source = sourceOptions.find { it.id == sourceId }
    val destinations = accounts.filter { it.id != sourceId && (!it.archived || original?.id != 0L && it.id == original?.destinationId) }
    val destination = if (external) null else destinations.find { it.id == destinationId }
    val isTransfer = type == MovementType.TRANSFER
    val crossCurrency = destination != null && source != null && source.currency != destination.currency
    val minor = parseMinor(amount)?.takeIf { it > 0L }
    val destinationMinor = if (crossCurrency) parseMinor(received)?.takeIf { it > 0L } else minor
    val categories = data.categories.filter {
        it.type == type && it.parentId == null && (!it.archived || original?.id != 0L && it.id == original?.category)
    }
    val root = categories.find { it.id == category }
    val originalSubcategory = original?.takeIf { it.id != 0L }?.subcategory
    val subcategories = remember(data.categories, root, subcategory, originalSubcategory) {
        data.movementSubcategories(root, subcategory, originalSubcategory)
    }
    val interval = intervalText.toIntOrNull()?.takeIf { it in 1..MAX_REPEAT_INTERVAL }
    val variable = repeat && onSaveRepeating != null && variableSelected
    val firstAllowed = if (scheduleOnly) today()
        else initialRepeat?.firstDay ?: (day + if (variable) 0 else 1)
    val monthEnd = initialRepeat?.monthEnd?.takeIf {
        !scheduleOnly && frequency == RepeatFrequency.MONTHLY && firstDay == initialRepeat?.firstDay
    } ?: MonthEnd.FIXED_DAY
    val settings = RepeatSettings(
        if (variable) RecurrenceMode.MANUAL else mode, frequency, firstDay, remaining, variable, monthEnd, interval ?: 1, endDay
    )
    val anchor = LocalDate.ofEpochDay(day).dayOfMonth
    val dateForPicker = firstDay ?: if (variable || monthEnd != MonthEnd.FIXED_DAY) firstAllowed
        else frequency.next(day, anchor, interval = settings.interval)
    val previewDay = settings.firstOccurrence(dateForPicker, anchor)
    val validEnd = endDay?.let { it >= previewDay } ?: true
    val repeatValid = !repeat || (interval != null && (remaining?.let { it > 0 } ?: true) && validEnd &&
        (firstDay?.let { it >= firstAllowed } ?: !scheduleOnly))
    val valid = source != null && (minor != null || variable) && repeatValid &&
        if (isTransfer) external || destination != null && (variable || destinationMinor != null)
        else root != null && subcategories.validSelection
    var choosingDate by rememberSaveable { mutableStateOf(false) }
    var choosingTime by rememberSaveable { mutableStateOf(false) }

    fun save() {
        val movement = Movement(
            id = original?.id ?: 0L, type = type, accountId = requireNotNull(source).id,
            amountMinor = if (variable) 0 else requireNotNull(minor), destinationId = if (isTransfer) destination?.id else null,
            receivedMinor = if (isTransfer && !external && !variable) destinationMinor else null,
            externalRecipient = recipient.trim().takeIf { isTransfer && external && it.isNotEmpty() },
            category = if (isTransfer) null else category,
            subcategory = if (isTransfer) null else subcategory,
            minuteOfDay = minute, note = note, day = day
        )
        if (repeat && onSaveRepeating != null) onSaveRepeating(movement, settings) else onSave(movement)
    }

    val fullScreen = initialRepeat != null
    MovementEditorPresentation(fullScreen) {
        val size = if (fullScreen) Modifier.fillMaxSize() else Modifier.fillMaxWidth().imePadding()
        Column(size.dismissKeyboardOnBackgroundTap()) {
            FormHeader(title, onClose, ::save, enabled = valid, busy = saving, confirmLabel = saveLabel, backLabel = text(Strings.string.copy_cancelar))
            Column(
                Modifier.fillMaxWidth().weight(1f, fill = fullScreen).verticalScroll(rememberScrollState())
                    .padding(horizontal = 22.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(MovementType.EXPENSE, MovementType.INCOME, MovementType.TRANSFER).forEach { option ->
                        FilterChip(selected = type == option, onClick = {
                            if (type != option) {
                                type = option
                                category = null
                                subcategory = null
                            }
                        }, label = { Text(text.label(option)) })
                    }
                }
                if (onSaveRepeating != null && repeat) {
                    RepeatSwitch(text(Strings.string.repeat_variable_amount), variable, onChange = { variableSelected = it })
                }
                if (variable) {
                    Text(text(Strings.string.repeat_variable_hint), style = MaterialTheme.typography.bodySmall)
                } else {
                    val requester = remember { FocusRequester() }
                    val keyboard = LocalSoftwareKeyboardController.current
                    val window = LocalWindowInfo.current
                    val amountLabel = (source?.currency ?: sourceCurrency)?.let {
                        text(Strings.string.amount_currency, it.name)
                    } ?: text(Strings.string.amount_label)
                    MoneyField(amountLabel, amount, { amount = it },
                        textStyle = MaterialTheme.typography.headlineMedium, modifier = Modifier.focusRequester(requester))
                    if (focusAmount) LaunchedEffect(Unit) {
                        snapshotFlow { window.isWindowFocused }.first { it }
                        requester.requestFocus()
                        keyboard?.show()
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (initialRepeat == null) OutlinedButton(onClick = {
                        focus.clearFocus()
                        choosingDate = true
                    }) {
                        Text(LocalDate.ofEpochDay(day).format(shortDate(text.locale)))
                    }
                    val selectedMinute = minute ?: DEFAULT_RECURRENCE_MINUTE.takeIf { repeat }
                    val clock = selectedMinute?.let { LocalTime.of(it / 60, it % 60) }
                    OutlinedButton(onClick = { choosingTime = true }) {
                        Text(clock?.format(timeFormat(text.locale)) ?: text(Strings.string.copy_anadir_hora))
                    }
                }

                AccountChoices(if (isTransfer) text(Strings.string.copy_origen) else text(Strings.string.copy_cuenta), sourceOptions, sourceId, data) {
                    sourceId = it
                    if (destinationId == it) destinationId = null
                }
                if (isTransfer) {
                    AccountChoices(text(Strings.string.copy_destino), destinations, destination?.id, data,
                        externalSelected = external,
                        onSelectExternal = { external = true; destinationId = null },
                    ) {
                        destinationId = it
                        external = false
                    }
                    if (external) OutlinedTextField(
                        recipient, { recipient = it.take(MAX_EXTERNAL_RECIPIENT_LENGTH) },
                        Modifier.fillMaxWidth(), label = { Text(text(Strings.string.transfer_external_recipient)) }, singleLine = true,
                    )
                    if (crossCurrency && !variable) MoneyField(text(Strings.string.received_amount_currency, destination?.currency?.name.orEmpty()), received, { received = it })
                } else {
                    Text(text(Strings.string.copy_categoria), style = MaterialTheme.typography.labelLarge)
                    CategoryChoices(categories, category) { selected ->
                        if (category != selected) {
                            category = selected
                            subcategory = null
                        }
                    }
                    if (categories.isEmpty()) Text(text(Strings.string.copy_crea_una_categoria_activa_para_registrar_este_movimiento))
                    subcategories.levels.forEach { level ->
                        key(level.parent.id) {
                            CategoryChoices(level.choices, level.selected?.id) { tapped ->
                                subcategory = level.selectionAfterTap(tapped, category, subcategory)
                            }
                        }
                    }
                    if (subcategory != null && !subcategories.validSelection) {
                        TextButton(onClick = { subcategory = null }) { Text(text(Strings.string.copy_quitar_subcategoria)) }
                    }
                }
                OutlinedTextField(note, { note = it }, Modifier.fillMaxWidth(), label = { Text(text(Strings.string.copy_nota_opcional)) }, maxLines = 2)
                if (onSaveRepeating != null) {
                    if (initialRepeat == null) Row(
                        Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(text(Strings.string.repeat_movement), modifier = Modifier.weight(1f))
                        Switch(checked = repeat, onCheckedChange = { repeat = it })
                    }
                    if (repeat) {
                        HorizontalDivider()
                        SelectField(
                            text(if (initialRepeat == null || scheduleOnly) Strings.string.repeat_first_date else Strings.string.repeat_next_date),
                            recurrenceDate(previewDay, text.locale),
                        ) {
                            focus.clearFocus()
                            choosingFirstDay = true
                        }
                        if (initialRepeat == null && firstDay != null) {
                            TextButton(onClick = { firstDay = null }) { Text(text(Strings.string.repeat_default_date)) }
                        }
                        if (firstDay?.let { it < firstAllowed } == true) {
                            Text(text(Strings.string.repeat_first_date_error), color = MaterialTheme.colorScheme.error)
                        }
                        Text(text(Strings.string.repeat_interval), style = MaterialTheme.typography.titleSmall)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            OutlinedTextField(intervalText, { intervalText = it.filter { digit -> digit in '0'..'9' }.take(3) },
                                modifier = Modifier.width(92.dp), singleLine = true, isError = interval == null,
                                label = { Text(text(Strings.string.repeat_interval_count)) },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
                            Box(Modifier.weight(1f)) {
                                Picker(text(Strings.string.copy_unidad), repeatUnits, frequency, { text(repeatUnitLabel(it)) }) {
                                    frequency = it
                                }
                            }
                        }
                        if (frequency == RepeatFrequency.BUSINESS_DAYS) {
                            Text(text(Strings.string.repeat_business_days_hint), style = MaterialTheme.typography.bodySmall)
                        }
                        if (monthEnd != MonthEnd.FIXED_DAY) {
                            Text(text(Strings.string.repeat_existing_month_rule, text.label(monthEnd)),
                                style = MaterialTheme.typography.bodySmall)
                        }
                        val endLabel = endDay?.let { recurrenceDate(it, text.locale) }
                            ?: remaining?.let { text(Strings.string.repeat_after_value, it) }
                            ?: text(Strings.string.repeat_never)
                        SelectField(text(Strings.string.repeat_ends), endLabel) {
                            focus.clearFocus()
                            choosingEnd = true
                        }
                        if (!validEnd) Text(text(Strings.string.repeat_end_before_start), color = MaterialTheme.colorScheme.error)
                        RepeatSwitch(text(Strings.string.repeat_automatic_toggle), !variable && mode == RecurrenceMode.AUTOMATIC,
                            enabled = !variable) { mode = if (it) RecurrenceMode.AUTOMATIC else RecurrenceMode.MANUAL }
                    }
                }
                Spacer(Modifier.height(12.dp))
            }
        }
    }
    if (choosingEnd) RecurrenceEndSheet(endDay, remaining, previewDay, { choosingEnd = false }) { end, count ->
        endDay = end
        remaining = count
        choosingEnd = false
    }
    if (choosingFirstDay) {
        DateSelectDialog(previewDay, { choosingFirstDay = false },
            title = text(if (initialRepeat == null || scheduleOnly) Strings.string.repeat_first_date else Strings.string.repeat_next_date),
            earliestDay = firstAllowed,
            applyLabel = text(Strings.string.copy_aplicar)
        ) {
            firstDay = it
            choosingFirstDay = false
        }
    }
    if (choosingDate && initialRepeat == null) DateSelectDialog(day, { choosingDate = false }, applyLabel = text(Strings.string.copy_aplicar)) {
        day = it
        choosingDate = false
    }
    if (choosingTime) {
        val initial = minute ?: DEFAULT_RECURRENCE_MINUTE.takeIf { repeat } ?: LocalTime.now().let { it.hour * 60 + it.minute }
        MovementTimeDialog(initial, { choosingTime = false }) {
            minute = it
            choosingTime = false
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MovementEditorPresentation(fullScreen: Boolean, content: @Composable () -> Unit) {
    if (fullScreen) {
        Dialog(
            onDismissRequest = {},
            properties = DialogProperties(
                dismissOnBackPress = false,
                dismissOnClickOutside = false,
                usePlatformDefaultWidth = false,
                decorFitsSystemWindows = false,
            ),
        ) {
            Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                Box(Modifier.safeDrawingPadding()) { content() }
            }
        }
    } else {
        ModalBottomSheet(
            onDismissRequest = {},
            sheetState = rememberModalBottomSheetState(
                skipPartiallyExpanded = true,
                confirmValueChange = { it != SheetValue.Hidden },
            ),
            dragHandle = null,
            properties = ModalBottomSheetProperties(shouldDismissOnBackPress = false),
        ) { content() }
    }
}

@Composable
private fun AccountChoices(
    label: String, accounts: List<Account>, selected: Long?, data: FinanceSnapshot,
    externalSelected: Boolean = false, onSelectExternal: (() -> Unit)? = null, onSelect: (Long) -> Unit,
) {
    Text(label, style = MaterialTheme.typography.labelLarge)
    val text = uiStrings()
    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        if (onSelectExternal != null) item {
            FilterChip(externalSelected, onSelectExternal, { Text(text(Strings.string.transfer_external_destination)) })
        }
        items(accounts, key = Account::id) { account ->
            FilterChip(selected == account.id, { onSelect(account.id) },
                leadingIcon = { FinanceIcon(account.icon ?: account.type.defaultIcon, account.iconColor, size = 22.dp) },
                label = {
                Column(Modifier.padding(vertical = 6.dp)) {
                    Text(account.name, maxLines = 1)
                    Text(money(data.balance(account), account.currency), style = MaterialTheme.typography.labelSmall)
                }
            })
        }
    }
}

private val repeatUnits = listOf(RepeatFrequency.DAILY, RepeatFrequency.BUSINESS_DAYS,
    RepeatFrequency.WEEKLY, RepeatFrequency.MONTHLY, RepeatFrequency.YEARLY)

private fun repeatUnitLabel(frequency: RepeatFrequency): Int = when (frequency) {
    RepeatFrequency.DAILY -> Strings.string.repeat_unit_day
    RepeatFrequency.BUSINESS_DAYS -> Strings.string.repeat_unit_business_days
    RepeatFrequency.WEEKLY, RepeatFrequency.EVERY_TWO_WEEKS -> Strings.string.repeat_unit_week
    RepeatFrequency.MONTHLY -> Strings.string.repeat_unit_month
    RepeatFrequency.YEARLY -> Strings.string.repeat_unit_year
}

@Composable
private fun RepeatSwitch(label: String, checked: Boolean, enabled: Boolean = true, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f))
        Switch(checked, onCheckedChange = onChange, enabled = enabled)
    }
}
