package com.saldoclaro.ui

import com.saldoclaro.ui.R as Strings

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.saldoclaro.domain.model.*
import com.saldoclaro.domain.rules.*
import android.icu.text.NumberFormat
import java.time.YearMonth

private const val REMAINING_KEY = "remaining"

private val chartColors = listOf(
    Color(0xFF369C87), Color(0xFF8473D3), Color(0xFFF39677),
    Color(0xFF4388BA), Color(0xFFCE6599), Color(0xFFD4AB4C), Color(0xFF788D98)
)

private data class Slice(
    val key: String, val label: String, val amountMinor: Long, val share: Double, val color: Color,
    val categoryId: String? = null
)

@Composable
fun CategoryChart(
    data: FinanceSnapshot, currency: CurrencyCode, month: YearMonth, cycle: MonthCycle,
    onCurrencyChange: ((CurrencyCode) -> Unit)? = null,
    offerAllTime: Boolean = false,
    throughDay: Long = Long.MAX_VALUE, comparisons: Map<String?, CategoryComparison> = emptyMap(),
) {
    val text = uiStrings()
    var type by rememberSaveable { mutableStateOf(MovementType.EXPENSE) }
    var allTime by rememberSaveable { mutableStateOf(false) }
    val period = cycle.window(month).takeUnless { offerAllTime && allTime }
    val totals = remember(data, currency, type, period, throughDay) { data.categoryTotalsIn(type, currency, period, throughDay) }
    val total = totals.sumOf(CategoryTotal::amountMinor)
    val slices = remember(totals, total, text) {
        val primaryCount = if (totals.size > chartColors.size) chartColors.lastIndex else totals.size
        buildList {
            totals.take(primaryCount).forEachIndexed { index, item ->
                add(Slice("category:${item.id.orEmpty()}", (if (data.categoryById[item.id] == null) text(Strings.string.copy_sin_categoria) else item.name), item.amountMinor,
                    item.amountMinor.toDouble() / total, chartColors[index], item.id))
            }
            if (primaryCount < totals.size) {
                val rest = totals.drop(primaryCount).sumOf(CategoryTotal::amountMinor)
                add(Slice(REMAINING_KEY, text(Strings.string.other_categories_count, totals.size - primaryCount), rest,
                    rest.toDouble() / total, chartColors.last()))
            }
        }
    }
    var selectedKey by rememberSaveable(type, currency, period?.toString()) { mutableStateOf<String?>(null) }
    val selected = slices.find { it.key == selectedKey }
    val kind = if (type == MovementType.EXPENSE) text(Strings.string.copy_gastos) else text(Strings.string.copy_ingresos)

    fun toggleType() {
        selectedKey = null
        type = if (type == MovementType.EXPENSE) MovementType.INCOME else MovementType.EXPENSE
    }

    Panel {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(text(Strings.string.copy_distribucion_por_categoria), style = MaterialTheme.typography.titleLarge)
                Text("${period?.let { cycle.periodLabel(month) } ?: text(Strings.string.copy_todo_el_historial)} · ${currency.name}",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            ChartFilters(type, { chosen -> type = chosen; selectedKey = null },
                allTime, { allTime = it }, offerAllTime, currency, onCurrencyChange)
        }
        Box(Modifier.fillMaxWidth().padding(vertical = 8.dp), contentAlignment = Alignment.Center) {
            Donut(slices, total, kind, selected, currency, ::toggleType)
        }
        if (slices.isEmpty()) {
            Text(if (type == MovementType.EXPENSE) text(Strings.string.copy_sin_gastos_para_esta_seleccion) else text(Strings.string.copy_sin_ingresos_para_esta_seleccion),
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        } else {
            HorizontalDivider()
            if (type == MovementType.EXPENSE && comparisons.isNotEmpty()) {
                Text(text(Strings.string.report_category_history), style = MaterialTheme.typography.bodySmall)
            }
            slices.forEach { slice ->
                val active = slice.key == selectedKey
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 48.dp).clip(RoundedCornerShape(12.dp))
                        .selectable(active, role = Role.Button) { selectedKey = if (active) null else slice.key }
                        .background(if (active) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent)
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(Modifier.size(10.dp).background(slice.color, CircleShape))
                    Column(Modifier.weight(1f)) {
                        Text(slice.label, style = MaterialTheme.typography.bodyMedium)
                        val percent = percentageFormatter()
                        Text(percentage(slice.share, percent), style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                        if (type == MovementType.EXPENSE && slice.key != REMAINING_KEY) {
                            comparisons[slice.categoryId]?.let { ComparisonLabel(it, currency) }
                        }
                    }
                    Text(money(slice.amountMinor, currency), style = MaterialTheme.typography.titleSmall,
                        textAlign = TextAlign.End, modifier = Modifier.widthIn(max = 128.dp))
                }
                if (active && slice.key == REMAINING_KEY) {
                    Column(Modifier.fillMaxWidth().padding(start = 28.dp, end = 8.dp, bottom = 4.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        totals.drop(chartColors.lastIndex).forEach { item ->
                            AmountRow(if (data.categoryById[item.id] == null) text(Strings.string.copy_sin_categoria) else item.name, money(item.amountMinor, currency))
                            if (type == MovementType.EXPENSE) comparisons[item.id]?.let { ComparisonLabel(it, currency) }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ComparisonLabel(comparison: CategoryComparison, currency: CurrencyCode) {
    val text = uiStrings()
    val change = comparison.change
    val number = percentageFormatter()
    val label = if (change == null) text(Strings.string.report_comparison_zero, money(comparison.averageMinor.toLong(), currency)) else {
        val direction = when {
            change > 0 -> "↑ "
            change < 0 -> "↓ "
            else -> ""
        }
        text(Strings.string.report_comparison, direction + number.format(kotlin.math.abs(change)))
    }
    Text(label, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelMedium)
}

@Composable
private fun ChartFilters(
    type: MovementType, onTypeChange: (MovementType) -> Unit,
    allTime: Boolean, onPeriodChange: (Boolean) -> Unit, offerAllTime: Boolean,
    currency: CurrencyCode, onCurrencyChange: ((CurrencyCode) -> Unit)?
) {
    val text = uiStrings()
    var expanded by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { expanded = true }) {
            Icon(Icons.Default.MoreVert, contentDescription = text(Strings.string.copy_filtros_de_la_grafica))
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            ChartOption(text(Strings.string.copy_gastos), type == MovementType.EXPENSE) { onTypeChange(MovementType.EXPENSE); expanded = false }
            ChartOption(text(Strings.string.copy_ingresos), type == MovementType.INCOME) { onTypeChange(MovementType.INCOME); expanded = false }
            if (offerAllTime) {
                HorizontalDivider()
                ChartOption(text(Strings.string.copy_este_mes), !allTime) { onPeriodChange(false); expanded = false }
                ChartOption(text(Strings.string.copy_todo_el_historial), allTime) { onPeriodChange(true); expanded = false }
            }
            if (onCurrencyChange != null) {
                HorizontalDivider()
                CurrencyCode.entries.forEach { option ->
                    ChartOption(option.name, option == currency) { onCurrencyChange(option); expanded = false }
                }
            }
        }
    }
}

@Composable
private fun ChartOption(label: String, selected: Boolean, onClick: () -> Unit) {
    val text = uiStrings()
    DropdownMenuItem(
        text = { Text(label) },
        onClick = onClick,
        trailingIcon = {
            if (selected) Icon(Icons.Default.Check, contentDescription = text(Strings.string.copy_seleccionado))
            else Spacer(Modifier.size(24.dp))
        }
    )
}

@Composable
private fun Donut(
    slices: List<Slice>, total: Long, kind: String, selected: Slice?,
    currency: CurrencyCode, onToggleType: () -> Unit
) {
    val text = uiStrings()
    val track = MaterialTheme.colorScheme.surfaceVariant
    Box(
        Modifier.size(172.dp).clip(CircleShape)
            .clickable(role = Role.Button, onClickLabel = if (kind == text(Strings.string.copy_gastos)) text(Strings.string.copy_mostrar_ingresos) else text(Strings.string.copy_mostrar_gastos),
                onClick = onToggleType),
        contentAlignment = Alignment.Center
    ) {
        Canvas(Modifier.matchParentSize()) {
            val width = 16.dp.toPx()
            val inset = Offset(width / 2, width / 2)
            val arcSize = Size(size.width - width, size.height - width)
            drawCircle(track, radius = arcSize.minDimension / 2, style = Stroke(width))
            var start = -90f
            slices.forEach { slice ->
                val sweep = (slice.share * 360).toFloat()
                val gap = if (slices.size == 1) 0f else minOf(2.4f, sweep / 4)
                val color = if (selected == null || selected == slice) slice.color else slice.color.copy(alpha = 0.30f)
                drawArc(color, start + gap / 2, sweep - gap, false, inset, arcSize, style = Stroke(width))
                start += sweep
            }
        }
        Column(
            Modifier.widthIn(max = 122.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            val percent = percentageFormatter()
            Text(if (selected == null) kind else percentage(selected.share, percent),
                style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center)
            Text(money(selected?.amountMinor ?: total, currency),
                style = MaterialTheme.typography.titleSmall, textAlign = TextAlign.Center)
        }
    }
}

private fun percentage(share: Double, format: NumberFormat): String {
    return if (share > 0.0 && share < 0.001) "< ${format.format(0.001)}" else format.format(share)
}
