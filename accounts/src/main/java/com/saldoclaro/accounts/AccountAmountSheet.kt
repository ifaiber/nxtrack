package com.saldoclaro.accounts

import com.saldoclaro.ui.R as Strings
import com.saldoclaro.ui.uiStrings

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.saldoclaro.domain.model.CurrencyCode
import com.saldoclaro.domain.model.amountInput
import com.saldoclaro.ui.money
import com.saldoclaro.ui.LocalMoneyFormat
import com.saldoclaro.ui.FormHeader
import com.saldoclaro.domain.model.parseMinor
import java.math.BigDecimal
import java.math.RoundingMode
import kotlin.math.absoluteValue

private val keyRows = listOf(
    listOf("7", "8", "9", "÷"),
    listOf("4", "5", "6", "×"),
    listOf("1", "2", "3", "−"),
    listOf("0", ",", "⌫", "+")
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AccountAmountSheet(
    title: String, original: Long, currency: CurrencyCode, signed: Boolean,
    onClose: () -> Unit, negativeError: Int = Strings.string.copy_el_limite_de_credito_debe_ser_cero_o_positivo,
    loan: Boolean = false, onApply: (Long) -> Unit
) {
    val text = uiStrings()
    val format = LocalMoneyFormat.current
    var digits by rememberSaveable { mutableStateOf(amountInput(original.absoluteValue)) }
    var debt by rememberSaveable { mutableStateOf(signed && original < 0L) }
    var operand by rememberSaveable { mutableStateOf<Long?>(null) }
    var operator by rememberSaveable { mutableStateOf<String?>(null) }
    var firstKey by rememberSaveable { mutableStateOf(true) }
    var error by rememberSaveable { mutableStateOf<String?>(null) }

    fun value(): Long? = parseMinor(digits.trimEnd('.'))
    fun result(): Long? {
        val left = operand ?: return value()
        if (digits.isBlank()) return null
        val right = value() ?: return null
        return calculate(left, right, requireNotNull(operator))
    }

    fun key(key: String) {
        error = null
        when (key) {
            "+", "−", "×", "÷" -> {
                if (operand != null && digits.isBlank()) {
                    operator = key
                } else {
                    val total = result()
                    if (total == null) {
                        error = text(Strings.string.copy_revisa_la_operacion_y_el_importe)
                        return
                    }
                    operand = total
                    operator = key
                    digits = ""
                    firstKey = false
                }
            }
            "⌫" -> {
                digits = digits.dropLast(1).let { if (operand == null) it.ifEmpty { "0" } else it }
                firstKey = false
            }
            else -> {
                val start = if (firstKey) "" else digits
                val next = if (key == ",") {
                    if ('.' in start) start else start.ifEmpty { "0" } + "."
                } else {
                    (start + key).trimStart('0').let { clean ->
                        when {
                            clean.isEmpty() -> "0"
                            clean.startsWith('.') -> "0$clean"
                            else -> clean
                        }
                    }
                }
                if (parseMinor(next.trimEnd('.')) != null) digits = next
                firstKey = false
            }
        }
    }

    fun applyAmount() {
        val amount = result()
        if (amount == null) {
            error = text(Strings.string.copy_revisa_la_operacion_y_el_importe)
        } else if (amount < 0L) {
            error = if (signed) text(if (loan) Strings.string.loan_sign_error
                    else Strings.string.copy_usa_un_importe_positivo_y_elige_disponible_o_deuda)
                else text(negativeError)
        } else {
            onApply(if (debt) -amount else amount)
        }
    }

    ModalBottomSheet(onDismissRequest = onClose, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.fillMaxWidth()) {
            FormHeader(title, onClose, ::applyAmount, confirmLabel = text(Strings.string.copy_aplicar_importe), backLabel = text(Strings.string.copy_cancelar))
            Column(
                Modifier.fillMaxWidth().weight(1f, fill = false).verticalScroll(rememberScrollState())
                    .padding(horizontal = 22.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                operand?.let {
                    Text("${money(it, currency)} $operator", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Text(
                    format.formatEditableAmount((if (debt) "-" else "") + digits.ifBlank { "0" }, currency),
                    modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                    textAlign = TextAlign.Center, style = MaterialTheme.typography.headlineLarge
                )
                if (signed) AccountChoice(
                    text(if (loan) Strings.string.loan_owes_me else Strings.string.copy_disponible),
                    text(if (loan) Strings.string.loan_i_owe else Strings.string.copy_deuda), debt,
                ) { debt = it }
                error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                keyRows.forEach { row ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        row.forEach { symbol ->
                            val label = when (symbol) {
                                "⌫" -> text(Strings.string.copy_borrar_ultimo_digito)
                                "÷" -> text(Strings.string.copy_dividir)
                                "×" -> text(Strings.string.copy_multiplicar)
                                "−" -> text(Strings.string.copy_restar)
                                "+" -> text(Strings.string.copy_sumar)
                                "," -> text(Strings.string.copy_separador_decimal)
                                else -> symbol
                            }
                            FilledTonalButton(
                                onClick = { key(symbol) },
                                modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                                    .semantics { contentDescription = label },
                                contentPadding = PaddingValues(0.dp)
                            ) { Text(if (symbol == ",") format.separators.decimal.toString() else symbol, style = MaterialTheme.typography.titleLarge) }
                        }
                    }
                }
                TextButton(onClick = {
                    digits = "0"; operand = null; operator = null; firstKey = true; error = null
                }) { Text(text(Strings.string.copy_limpiar)) }
            }
        }
    }
}

private fun calculate(left: Long, right: Long, operation: String): Long? {
    val first = BigDecimal.valueOf(left, 2)
    val second = BigDecimal.valueOf(right, 2)
    val answer = when (operation) {
        "+" -> first + second
        "−" -> first - second
        "×" -> first * second
        "÷" -> if (right == 0L) return null else first.divide(second, 2, RoundingMode.HALF_UP)
        else -> return null
    }
    return parseMinor(answer.setScale(2, RoundingMode.HALF_UP).toPlainString())
}
