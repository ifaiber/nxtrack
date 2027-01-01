package com.saldoclaro.settings

import com.saldoclaro.ui.R as Strings
import com.saldoclaro.ui.uiStrings

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.saldoclaro.domain.model.CurrencyCode
import com.saldoclaro.domain.model.MoneyFormat
import com.saldoclaro.domain.model.MoneySeparators
import com.saldoclaro.ui.FormDialog

@Composable
internal fun MoneyFormatDialog(
    format: MoneyFormat, currency: CurrencyCode, onClose: () -> Unit, onSave: (MoneyFormat) -> Unit
) {
    val text = uiStrings()
    var separators by rememberSaveable { mutableStateOf(format.separators) }
    var currencyFirst by rememberSaveable { mutableStateOf(format.currencyFirst) }
    var showZeros by rememberSaveable { mutableStateOf(format.showZeros) }

    FormDialog(text(Strings.string.copy_formato_de_moneda), onClose, {
        onSave(MoneyFormat(separators, currencyFirst, showZeros))
    }, confirmLabel = text(Strings.string.copy_guardar)) {
        Column(Modifier.selectableGroup()) {
            MoneySeparators.entries.forEach { option ->
                val checked = separators == option
                val example = MoneyFormat(option, currencyFirst, true).format(123456700L, currency)
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 48.dp).selectable(checked, role = Role.RadioButton) {
                        separators = option
                    },
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    RadioButton(checked, onClick = null)
                    Text(example)
                }
            }
        }
        HorizontalDivider()
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(text(Strings.string.copy_codigo_de_moneda_al_inicio), modifier = Modifier.weight(1f))
            Switch(currencyFirst, { currencyFirst = it })
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(text(Strings.string.copy_mostrar_decimales_en_importes_enteros), modifier = Modifier.weight(1f))
            Switch(showZeros, { showZeros = it })
        }
        Text(MoneyFormat(separators, currencyFirst, showZeros).format(123456700L, currency),
            style = MaterialTheme.typography.titleMedium)
    }
}
