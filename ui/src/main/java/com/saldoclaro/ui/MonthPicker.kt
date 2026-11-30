package com.saldoclaro.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.saldoclaro.ui.R as Strings
import java.time.YearMonth
import java.time.format.TextStyle

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MonthPicker(
    selected: YearMonth,
    current: YearMonth,
    onDismiss: () -> Unit,
    first: YearMonth? = null,
    last: YearMonth? = null,
    currentLabel: String = uiStrings()(Strings.string.copy_este_mes),
    onSelect: (YearMonth) -> Unit,
) {
    val text = uiStrings()
    var year by rememberSaveable(selected.year) { mutableIntStateOf(selected.year) }
    ModalBottomSheet(onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(text(Strings.string.report_select_month), style = MaterialTheme.typography.titleLarge)
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween) {
                IconButton(onClick = { year-- }, enabled = year > (first?.year ?: 1)) {
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, text(Strings.string.report_previous_year))
                }
                Text(year.toString(), style = MaterialTheme.typography.titleMedium)
                IconButton(onClick = { year++ }, enabled = year < (last?.year ?: 9999)) {
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, text(Strings.string.report_next_year))
                }
            }
            (1..12).chunked(3).forEach { months ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    months.forEach { number ->
                        val month = YearMonth.of(year, number)
                        val label = month.month.getDisplayName(TextStyle.SHORT_STANDALONE, text.locale)
                            .replaceFirstChar { it.titlecase(text.locale) }
                        FilterChip(selected = month == selected,
                            onClick = { onSelect(month) }, enabled = (first == null || month >= first) && (last == null || month <= last),
                            label = { Text(label) }, modifier = Modifier.weight(1f))
                    }
                }
            }
            TextButton(onClick = { onSelect(current) }) { Text(currentLabel) }
        }
    }
}
