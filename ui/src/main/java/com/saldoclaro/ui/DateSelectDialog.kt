package com.saldoclaro.ui

import com.saldoclaro.ui.R as Strings

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import java.time.LocalDate

private const val MILLIS_PER_DAY = 86_400_000L

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DateSelectDialog(
    day: Long,
    onClose: () -> Unit,
    title: String = uiStrings()(Strings.string.copy_fecha_del_movimiento),
    earliestDay: Long? = null,
    applyLabel: String = uiStrings()(Strings.string.copy_aplicar_fecha),
    latestDay: Long? = null,
    onSet: (Long) -> Unit
) {
    val text = uiStrings()
    val dayRange = (earliestDay ?: Long.MIN_VALUE)..(latestDay ?: Long.MAX_VALUE)
    val initialDay = day.coerceIn(dayRange)
    val initialYear = LocalDate.ofEpochDay(initialDay).year
    val selectableDates = remember(dayRange) {
        object : SelectableDates {
            override fun isSelectableDate(utcTimeMillis: Long): Boolean =
                Math.floorDiv(utcTimeMillis, MILLIS_PER_DAY) in dayRange

            override fun isSelectableYear(year: Int): Boolean =
                LocalDate.of(year, 12, 31).toEpochDay() >= dayRange.first &&
                    LocalDate.of(year, 1, 1).toEpochDay() <= dayRange.last
        }
    }
    val state = rememberDatePickerState(
        initialSelectedDateMillis = initialDay * MILLIS_PER_DAY,
        yearRange = minOf(initialYear, 1900)..maxOf(initialYear, 2100),
        selectableDates = selectableDates
    )
    // Material returns UTC midnight. Keep the selected day independent of the device time zone.
    val selectedDay = state.selectedDateMillis?.let { Math.floorDiv(it, MILLIS_PER_DAY) }
        ?.takeIf { it in dayRange }
    DatePickerDialog(
        onDismissRequest = onClose,
        dismissButton = { TextButton(onClick = onClose) { Text(text(Strings.string.copy_cancelar)) } },
        confirmButton = {
            TextButton(onClick = { selectedDay?.let(onSet) }, enabled = selectedDay != null) {
                Text(applyLabel)
            }
        }
    ) {
        DatePicker(
            state = state,
            title = { Text(title, Modifier.padding(start = 24.dp, top = 16.dp, end = 16.dp)) }
        )
    }
}
