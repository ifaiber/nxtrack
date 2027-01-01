package com.saldoclaro.ui

import com.saldoclaro.ui.R as Strings

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.saldoclaro.domain.model.*
import com.saldoclaro.domain.rules.*
import java.time.YearMonth
import java.time.format.DateTimeFormatter

@Composable
fun YearMonth.monthLabel(): String {
    val locale = uiStrings().locale
    return format(DateTimeFormatter.ofPattern("MMMM yyyy", locale)).replaceFirstChar { it.titlecase(locale) }
}

@Composable
fun DateWindow.dateLabel(): String {
    val formatter = DateTimeFormatter.ofPattern("d MMM uuuu", uiStrings().locale)
    return "${start.format(formatter)} – ${end.format(formatter)}"
}

@Composable
fun MonthCycle.periodLabel(month: YearMonth): String =
    if (startDay == 1) month.monthLabel() else window(month).dateLabel()

val MaterialTheme.incomeColor: Color
    @Composable get() = colorScheme.tertiary
val MaterialTheme.expenseColor: Color
    @Composable get() = colorScheme.error

@Composable
fun MonthStepper(
    month: YearMonth, cycle: MonthCycle, onChoose: () -> Unit,
    onChange: (YearMonth) -> Unit,
) {
    val text = uiStrings()
    PeriodStepper(
        cycle.periodLabel(month), onChoose,
        text(Strings.string.copy_mes_anterior), text(Strings.string.copy_mes_siguiente),
        onPrevious = if (month.year > 1 || month.monthValue > 1) { { onChange(month.minusMonths(1)) } } else null,
        onNext = if (month.year < 9999 || month.monthValue < 12) { { onChange(month.plusMonths(1)) } } else null,
    )
}

@Composable
fun PeriodStepper(
    label: String, onChoose: () -> Unit, previousLabel: String, nextLabel: String,
    onPrevious: (() -> Unit)?, onNext: (() -> Unit)?,
) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = { onPrevious?.invoke() }, enabled = onPrevious != null) {
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = previousLabel)
        }
        TextButton(onClick = onChoose, modifier = Modifier.weight(1f)) {
            Icon(Icons.Default.DateRange, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text(label, style = MaterialTheme.typography.titleMedium)
        }
        IconButton(onClick = { onNext?.invoke() }, enabled = onNext != null) {
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = nextLabel)
        }
    }
}

@Composable
fun DailyBars(days: List<DailyFlow>, window: DateWindow) {
    val text = uiStrings()
    val high = days.maxOfOrNull { maxOf(it.income, it.expense) }?.coerceAtLeast(1L) ?: return
    val income = MaterialTheme.incomeColor
    val expense = MaterialTheme.expenseColor
    val grid = MaterialTheme.colorScheme.outlineVariant
    Canvas(Modifier.fillMaxWidth().height(122.dp).semantics {
        contentDescription = text(Strings.string.copy_grafico_de_ingresos_y_gastos_por_dia_los_totales_estan_debajo)
    }) {
        repeat(4) { line ->
            val y = size.height * line / 3f
            drawLine(grid, Offset(0f, y), Offset(size.width, y))
        }
        val cell = size.width / days.size
        val width = (cell * 0.30f).coerceAtMost(8.dp.toPx())
        days.forEachIndexed { index, day ->
            fun bar(value: Long, color: Color, left: Float) {
                if (value <= 0L) return
                val height = (size.height * (value.toDouble() / high)).toFloat()
                drawRoundRect(color, Offset(left, size.height - height),
                    Size(width, height), CornerRadius(width / 3))
            }
            bar(day.income, income, cell * (index + 0.12f))
            bar(day.expense, expense, cell * (index + 0.53f))
        }
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        val formatter = DateTimeFormatter.ofPattern("d MMM", text.locale)
        Text(window.start.format(formatter), style = MaterialTheme.typography.labelSmall)
        Text(window.end.format(formatter), style = MaterialTheme.typography.labelSmall)
    }
}

@Composable
fun AmountRow(label: String, amount: String, color: Color = MaterialTheme.colorScheme.onSurface) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
        Text(amount, color = color, style = MaterialTheme.typography.titleSmall)
    }
}
