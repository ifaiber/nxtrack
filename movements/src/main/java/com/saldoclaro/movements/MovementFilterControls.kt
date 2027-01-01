package com.saldoclaro.movements

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.saldoclaro.domain.model.DateWindow
import com.saldoclaro.domain.model.FinanceSnapshot
import com.saldoclaro.domain.model.MonthCycle
import com.saldoclaro.domain.rules.MovementPeriod
import com.saldoclaro.domain.rules.movementSearchKey
import com.saldoclaro.ui.DateSelectDialog
import com.saldoclaro.ui.FinanceIcon
import com.saldoclaro.ui.R as Strings
import com.saldoclaro.ui.dateLabel
import com.saldoclaro.ui.periodLabel
import com.saldoclaro.ui.uiStrings
import java.time.DayOfWeek
import java.time.LocalDate

@Composable
internal fun MovementPeriodBar(
    period: MovementPeriod,
    label: String,
    category: String?,
    onPeriods: () -> Unit,
    onStep: (Long) -> Unit,
    onCategories: () -> Unit,
    onClearCategory: () -> Unit,
) {
    val text = uiStrings()
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        TextButton(onClick = onPeriods, modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(horizontal = 6.dp)) {
            Icon(Icons.Default.DateRange, contentDescription = null, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(6.dp))
            Text(label, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        if (period.canStep) {
            IconButton(onClick = { onStep(-1) }) {
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, text(Strings.string.movement_previous_period))
            }
            IconButton(onClick = { onStep(1) }) {
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, text(Strings.string.movement_next_period))
            }
        }
        IconButton(onClick = onCategories) {
            Icon(Icons.AutoMirrored.Filled.List, text(Strings.string.movement_filter_category))
        }
    }
    if (category != null) InputChip(
        selected = true,
        onClick = onClearCategory,
        label = { Text(category, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        trailingIcon = {
            Icon(Icons.Default.Close, text(Strings.string.movement_clear_category), Modifier.size(18.dp))
        },
    )
}

@Composable
internal fun movementPeriodLabel(
    period: MovementPeriod,
    anchor: LocalDate,
    cycle: MonthCycle,
    window: DateWindow?,
): String = when (period) {
    MovementPeriod.DAY -> anchor.localizedDate(uiStrings().locale)
    MovementPeriod.MONTH -> cycle.periodLabel(cycle.monthContaining(anchor))
    MovementPeriod.YEAR -> anchor.year.toString()
    MovementPeriod.WEEK, MovementPeriod.CUSTOM -> requireNotNull(window).dateLabel()
    MovementPeriod.ALL -> uiStrings()(Strings.string.copy_todo_el_historial)
}

private val MovementPeriod.label: Int get() = when (this) {
    MovementPeriod.DAY -> Strings.string.movement_period_today
    MovementPeriod.WEEK -> Strings.string.movement_period_week
    MovementPeriod.MONTH -> Strings.string.copy_este_mes
    MovementPeriod.YEAR -> Strings.string.movement_period_year
    MovementPeriod.ALL -> Strings.string.copy_todo_el_historial
    MovementPeriod.CUSTOM -> Strings.string.movement_period_custom
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun MovementPeriodSheet(
    selected: MovementPeriod,
    today: LocalDate,
    cycle: MonthCycle,
    firstDay: DayOfWeek,
    custom: DateWindow?,
    onClose: () -> Unit,
    onSelect: (MovementPeriod, DateWindow?) -> Unit,
) {
    val text = uiStrings()
    var choosingStart by rememberSaveable { mutableStateOf(false) }
    var startDay by rememberSaveable { mutableStateOf<Long?>(null) }
    val rangeStart = startDay
    when {
        rangeStart != null -> DateSelectDialog(
            day = custom?.end?.toEpochDay() ?: today.toEpochDay(),
            onClose = onClose,
            title = text(Strings.string.movement_period_end),
            earliestDay = rangeStart,
            applyLabel = text(Strings.string.copy_aplicar),
        ) { end ->
            onSelect(MovementPeriod.CUSTOM, DateWindow(
                LocalDate.ofEpochDay(rangeStart), LocalDate.ofEpochDay(end).plusDays(1),
            ))
        }
        choosingStart -> DateSelectDialog(
            day = custom?.start?.toEpochDay() ?: today.toEpochDay(),
            onClose = onClose,
            title = text(Strings.string.movement_period_start),
            applyLabel = text(Strings.string.copy_siguiente),
        ) {
            choosingStart = false
            startDay = it
        }
        else -> ModalBottomSheet(
            onDismissRequest = onClose,
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        ) {
            Column(Modifier.verticalScroll(rememberScrollState()).selectableGroup().padding(bottom = 16.dp)) {
                Text(text(Strings.string.movement_period), Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
                    style = MaterialTheme.typography.titleLarge)
                MovementPeriod.entries.forEach { period ->
                    val subtitle = when (period) {
                        MovementPeriod.ALL -> null
                        MovementPeriod.CUSTOM -> custom?.dateLabel()
                        else -> movementPeriodLabel(period, today, cycle, period.window(today, cycle, firstDay, null))
                    }
                    ListItem(
                        headlineContent = { Text(text(period.label)) },
                        supportingContent = subtitle?.let { { Text(it) } },
                        trailingContent = if (period == selected) {
                            { Icon(Icons.Default.Check, contentDescription = null, tint = MaterialTheme.colorScheme.primary) }
                        } else null,
                        modifier = Modifier.selectable(selected = period == selected, role = Role.RadioButton) {
                            if (period == MovementPeriod.CUSTOM) choosingStart = true
                            else onSelect(period, null)
                        },
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun MovementCategorySheet(
    data: FinanceSnapshot,
    selectedId: String?,
    onClose: () -> Unit,
    onSelect: (String?) -> Unit,
) {
    val text = uiStrings()
    var query by rememberSaveable { mutableStateOf("") }
    val entries = remember(data.categories) {
        data.categories.map { category ->
            category to data.categoryPath(category.id).joinToString(" › ") { it.name }
        }.sortedBy { (_, path) -> movementSearchKey(path) }
    }
    val search = remember(query) { movementSearchKey(query) }
    val results = remember(entries, search) { entries.filter { movementSearchKey(it.second).contains(search) } }
    ModalBottomSheet(
        onDismissRequest = onClose,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        Text(text(Strings.string.movement_filter_category),
            Modifier.padding(horizontal = 20.dp, vertical = 8.dp), style = MaterialTheme.typography.titleLarge)
        OutlinedTextField(
            query, { query = it }, Modifier.fillMaxWidth().padding(horizontal = 20.dp),
            label = { Text(text(Strings.string.movement_search_category)) },
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
            singleLine = true,
        )
        LazyColumn(
            Modifier.heightIn(max = 360.dp).selectableGroup(),
            contentPadding = PaddingValues(bottom = 16.dp),
        ) {
            item {
                ListItem(
                    headlineContent = { Text(text(Strings.string.movement_all_categories)) },
                    trailingContent = if (selectedId == null) {
                        { Icon(Icons.Default.Check, contentDescription = null, tint = MaterialTheme.colorScheme.primary) }
                    } else null,
                    modifier = Modifier.selectable(selected = selectedId == null, role = Role.RadioButton) { onSelect(null) },
                )
            }
            items(results, key = { it.first.id }) { (category, path) ->
                val selected = selectedId == category.id
                ListItem(
                    headlineContent = { Text(path) },
                    leadingContent = { FinanceIcon(category.icon, category.iconColor, size = 32.dp) },
                    trailingContent = if (selected) {
                        { Icon(Icons.Default.Check, contentDescription = null, tint = MaterialTheme.colorScheme.primary) }
                    } else null,
                    modifier = Modifier.selectable(selected = selected, role = Role.RadioButton) { onSelect(category.id) },
                )
            }
            if (results.isEmpty()) item {
                Text(text(Strings.string.copy_no_hay_resultados_para_esa_busqueda),
                    Modifier.padding(horizontal = 20.dp, vertical = 8.dp))
            }
        }
    }
}
