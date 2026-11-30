package com.saldoclaro.movements

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.saldoclaro.ui.DateSelectDialog
import com.saldoclaro.ui.SelectField
import com.saldoclaro.ui.dismissKeyboardOnBackgroundTap
import com.saldoclaro.ui.uiStrings
import com.saldoclaro.ui.R as Strings
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

private enum class EndChoice { NEVER, DATE, COUNT }

internal fun recurrenceDate(day: Long, locale: Locale): String =
    LocalDate.ofEpochDay(day).format(DateTimeFormatter.ofPattern("d MMM uuuu", locale))

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun RecurrenceEndSheet(
    endDay: Long?, remaining: Int?, firstDay: Long,
    onClose: () -> Unit, onApply: (Long?, Int?) -> Unit,
) {
    val text = uiStrings()
    var choice by rememberSaveable {
        mutableStateOf(when {
            endDay != null -> EndChoice.DATE
            remaining != null -> EndChoice.COUNT
            else -> EndChoice.NEVER
        })
    }
    var date by rememberSaveable { mutableLongStateOf(endDay ?: firstDay) }
    var count by rememberSaveable { mutableStateOf(remaining?.toString() ?: "12") }
    var pickingDate by rememberSaveable { mutableStateOf(false) }
    val occurrences = count.toIntOrNull()?.takeIf { it > 0 }
    val valid = when (choice) {
        EndChoice.NEVER -> true
        EndChoice.DATE -> date >= firstDay
        EndChoice.COUNT -> occurrences != null
    }

    ModalBottomSheet(onDismissRequest = onClose, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.fillMaxWidth().dismissKeyboardOnBackgroundTap().imePadding().weight(1f, fill = false).verticalScroll(rememberScrollState())
            .padding(horizontal = 22.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(text(Strings.string.repeat_ends), style = MaterialTheme.typography.titleLarge)
            Column(Modifier.selectableGroup()) {
                EndOption(text(Strings.string.repeat_never), choice == EndChoice.NEVER) { choice = EndChoice.NEVER }
                EndOption(text(Strings.string.repeat_on_date), choice == EndChoice.DATE) { choice = EndChoice.DATE }
                if (choice == EndChoice.DATE) {
                    SelectField(text(Strings.string.repeat_on_date), recurrenceDate(date, text.locale)) { pickingDate = true }
                }
                EndOption(text(Strings.string.repeat_after_count), choice == EndChoice.COUNT) { choice = EndChoice.COUNT }
                if (choice == EndChoice.COUNT) {
                    OutlinedTextField(count, { count = it.filter { digit -> digit in '0'..'9' }.take(6) },
                        modifier = Modifier.fillMaxWidth(), singleLine = true, isError = occurrences == null,
                        label = { Text(text(Strings.string.repeat_occurrence_count)) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
                }
            }
            Button(onClick = {
                onApply(date.takeIf { choice == EndChoice.DATE }, occurrences.takeIf { choice == EndChoice.COUNT })
            }, enabled = valid, modifier = Modifier.fillMaxWidth()) { Text(text(Strings.string.budget_scope_done)) }
        }
    }

    if (pickingDate) DateSelectDialog(date, { pickingDate = false }, title = text(Strings.string.repeat_on_date),
        earliestDay = firstDay, applyLabel = text(Strings.string.copy_aplicar)) {
        date = it
        pickingDate = false
    }
}

@Composable
private fun EndOption(label: String, selected: Boolean, onSelect: () -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).selectable(selected, role = Role.RadioButton, onClick = onSelect),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        RadioButton(selected, onClick = null)
        Text(label)
    }
}
