package com.saldoclaro.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.saldoclaro.domain.rules.AccountProjection
import com.saldoclaro.domain.model.CurrencyCode
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

@Composable
fun ProjectedBalance(projection: AccountProjection, currency: CurrencyCode, close: LocalDate) {
    val text = uiStrings()
    val format = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(text.locale)
    AmountRow(text(R.string.liquidity_projected), money(projection.closingMinor, currency))
    Text(text(R.string.liquidity_at_close, close.format(format)), style = MaterialTheme.typography.bodySmall)
    if (projection.hasUnknownAmounts) {
        Text(text(R.string.liquidity_unknown), style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
fun LiquidityWarning(projection: AccountProjection, currency: CurrencyCode, onEnable: (() -> Unit)? = null) {
    val shortage = projection.shortage ?: return
    val text = uiStrings()
    val format = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(text.locale)
    Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.errorContainer, contentColor = MaterialTheme.colorScheme.onErrorContainer) {
        Column(Modifier.padding(12.dp)) {
            Text(text(R.string.liquidity_warning_title), style = MaterialTheme.typography.labelLarge)
            Text(text(R.string.liquidity_warning, money(shortage.missingMinor, currency),
                LocalDate.ofEpochDay(shortage.day).format(format)), style = MaterialTheme.typography.bodySmall)
            if (onEnable != null) TextButton(onClick = onEnable) { Text(text(R.string.repeat_enable_notifications)) }
        }
    }
}

@Composable
fun BalanceTimeline(projection: AccountProjection) {
    val text = uiStrings()
    val description = text(R.string.liquidity_chart_legend)
    val historyColor = MaterialTheme.colorScheme.primary
    val forecastColor = MaterialTheme.colorScheme.tertiary
    val grid = MaterialTheme.colorScheme.outlineVariant
    val history = projection.history
    val forecast = listOf(projection.currentMinor) + projection.forecast
    val min = minOf(history.minOrNull() ?: 0L, forecast.minOrNull() ?: 0L, 0L).toDouble()
    val max = maxOf(history.maxOrNull() ?: 0L, forecast.maxOrNull() ?: 0L, 0L).toDouble()
    val span = (max - min).coerceAtLeast(1.0)
    Text(text(R.string.liquidity_chart), style = MaterialTheme.typography.titleMedium)
    Canvas(Modifier.fillMaxWidth().height(124.dp).semantics { contentDescription = description }) {
        val pad = 4.dp.toPx()
        fun y(amount: Long): Float = size.height - pad - ((amount - min) / span).toFloat() * (size.height - 2 * pad)
        val middle = size.width / 2
        fun path(values: List<Long>, x: (Int) -> Float) = Path().apply {
            values.forEachIndexed { index, amount ->
                if (index == 0) moveTo(x(index), y(amount)) else lineTo(x(index), y(amount))
            }
        }
        drawLine(grid, Offset(0f, y(0)), Offset(size.width, y(0)))
        drawLine(grid, Offset(middle, 0f), Offset(middle, size.height))
        drawPath(path(history) { middle * it / (history.size - 1).coerceAtLeast(1) }, historyColor,
            style = Stroke(width = 2.dp.toPx()))
        drawPath(path(forecast) { middle + middle * (it - 1).coerceAtLeast(0) / (forecast.size - 2).coerceAtLeast(1) },
            forecastColor, style = Stroke(width = 2.dp.toPx(), pathEffect = PathEffect.dashPathEffect(
                floatArrayOf(5.dp.toPx(), 4.dp.toPx())
            )))
    }
    Text(description, style = MaterialTheme.typography.bodySmall)
}
