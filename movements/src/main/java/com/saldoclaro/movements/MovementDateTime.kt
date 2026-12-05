package com.saldoclaro.movements

import com.saldoclaro.ui.R as Strings
import com.saldoclaro.ui.uiStrings

import android.text.format.DateFormat

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.saldoclaro.ui.FormDialog

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun MovementTimeDialog(initialMinute: Int, onClose: () -> Unit, onSet: (Int) -> Unit) {
    val text = uiStrings()
    val initialHour = initialMinute / 60
    val use24Hour = DateFormat.is24HourFormat(LocalContext.current)
    fun hourLabel(value: Int) = if (use24Hour) twoDigits(value) else displayHour(value)
    val state = rememberTimePickerState(initialHour, initialMinute % 60, is24Hour = use24Hour)
    var dial by rememberSaveable { mutableStateOf(false) }
    var hour by rememberSaveable { mutableStateOf(hourLabel(initialHour)) }
    var minute by rememberSaveable { mutableStateOf(twoDigits(initialMinute % 60)) }
    var afternoon by rememberSaveable { mutableStateOf(initialHour >= 12) }
    val enteredHour = hour.toIntOrNull()?.takeIf { it in (if (use24Hour) 0..23 else 1..12) }
    val enteredMinute = minute.toIntOrNull()?.takeIf { it in 0..59 }
    val typedHour = enteredHour?.let { if (use24Hour) it else it % 12 + if (afternoon) 12 else 0 }

    FormDialog(
        text(Strings.string.copy_hora_del_movimiento), onClose, onApply = {
            onSet(if (dial) state.hour * 60 + state.minute
                else requireNotNull(typedHour) * 60 + requireNotNull(enteredMinute))
        }, enabled = dial || typedHour != null && enteredMinute != null,
        confirmLabel = text(Strings.string.copy_aplicar_hora)
    ) {
        if (dial) {
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { TimePicker(state) }
        } else {
            Row(
                Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                TimePart(text(Strings.string.copy_hora), hour, enteredHour == null, Modifier.weight(1f)) { hour = it }
                Text(":", style = MaterialTheme.typography.headlineSmall)
                TimePart(text(Strings.string.copy_minutos), minute, enteredMinute == null, Modifier.weight(1f)) { minute = it }
                if (!use24Hour) Column {
                    FilterChip(!afternoon, { afternoon = false }, { Text("AM") })
                    FilterChip(afternoon, { afternoon = true }, { Text("PM") })
                }
            }
        }
        TextButton(enabled = dial || typedHour != null && enteredMinute != null, onClick = {
            if (dial) {
                hour = hourLabel(state.hour)
                minute = twoDigits(state.minute)
                afternoon = state.hour >= 12
            } else {
                state.hour = requireNotNull(typedHour)
                state.minute = requireNotNull(enteredMinute)
            }
            dial = !dial
        }) { Text(if (dial) text(Strings.string.copy_escribir_hora) else text(Strings.string.copy_usar_reloj)) }
    }
}

@Composable
private fun TimePart(label: String, value: String, invalid: Boolean, modifier: Modifier, onChange: (String) -> Unit) {
    OutlinedTextField(
        value, { onChange(it.filter { char -> char in '0'..'9' }.take(2)) },
        modifier = modifier, label = { Text(label) }, isError = invalid && value.isNotEmpty(),
        singleLine = true, textStyle = MaterialTheme.typography.headlineSmall,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
    )
}

private fun displayHour(hour: Int): String = (hour % 12).let { if (it == 0) "12" else it.toString() }
private fun twoDigits(value: Int): String = value.toString().padStart(2, '0')
