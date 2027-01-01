package com.saldoclaro.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.saldoclaro.domain.rules.BudgetPace
import com.saldoclaro.domain.rules.PaceStatus

@Composable
fun BudgetPaceBar(spent: Long, limit: Long, pace: BudgetPace?) {
    val text = uiStrings()
    val fill = when {
        spent > limit || pace?.status == PaceStatus.FAST -> MaterialTheme.expenseColor
        pace?.status == PaceStatus.CAUTION -> Color(0xFFBC781A)
        else -> MaterialTheme.colorScheme.primary
    }
    Box(Modifier.fillMaxWidth().height(14.dp), contentAlignment = Alignment.Center) {
        LinearProgressIndicator(
            progress = { if (limit <= 0) 0f else (spent.toDouble() / limit).toFloat().coerceIn(0f, 1f) },
            modifier = Modifier.fillMaxWidth(), color = fill
        )
        if (pace != null) {
            val marker = MaterialTheme.colorScheme.onSurface
            Canvas(Modifier.matchParentSize()) {
                val inset = 1.dp.toPx()
                val x = size.width * pace.elapsedShare
                val position = x.coerceIn(inset, maxOf(inset, size.width - inset))
                drawLine(marker, Offset(position, 0f), Offset(position, size.height), strokeWidth = inset * 2)
            }
        }
    }
    if (pace != null) {
        val label = when (pace.status) {
            PaceStatus.ON_TRACK -> R.string.pace_on_track
            PaceStatus.CAUTION -> R.string.pace_caution
            PaceStatus.FAST -> R.string.pace_fast
        }
        val elapsed = percentageFormatter(fractionDigits = 0).format(pace.elapsedShare.toDouble())
        Text(text(R.string.pace_elapsed, text(label), elapsed), style = MaterialTheme.typography.bodySmall,
            color = if (pace.status == PaceStatus.ON_TRACK) MaterialTheme.incomeColor
                else if (pace.status == PaceStatus.FAST) MaterialTheme.expenseColor
                else MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
