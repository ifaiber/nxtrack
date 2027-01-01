package com.saldoclaro.movements

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.ui.Alignment
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.saldoclaro.domain.model.CurrencyCode
import com.saldoclaro.domain.model.MovementType
import com.saldoclaro.domain.rules.formatAmountExpression
import com.saldoclaro.domain.model.normalizeInput
import com.saldoclaro.ui.LocalMoneyFormat
import com.saldoclaro.ui.R as Strings
import com.saldoclaro.ui.expenseColor
import com.saldoclaro.ui.incomeColor
import com.saldoclaro.ui.uiStrings

internal enum class AmountField { SOURCE, RECEIVED }

@Composable
internal fun MovementAmount(
    label: String, expression: String, currency: CurrencyCode?, type: MovementType,
    selected: Boolean, compact: Boolean = false, onClick: () -> Unit,
) {
    val format = LocalMoneyFormat.current
    val value = format.formatAmountExpression(expression.ifEmpty { "0" })
    val display = when {
        currency == null -> value
        format.currencyFirst -> "${currency.name} $value"
        else -> "$value ${currency.name}"
    }
    val colors = MaterialTheme.colorScheme
    val tint = when (type) {
        MovementType.EXPENSE -> MaterialTheme.expenseColor
        MovementType.INCOME -> MaterialTheme.incomeColor
        MovementType.TRANSFER -> colors.onSurface
    }
    Column {
        TextButton(
            onClick = onClick,
            modifier = Modifier.fillMaxWidth().semantics { contentDescription = "$label, $display" },
        ) {
            Text(
                display, textAlign = TextAlign.Center, maxLines = if (compact) 1 else 2,
                overflow = TextOverflow.Ellipsis,
                style = if (compact) MaterialTheme.typography.titleLarge else MaterialTheme.typography.headlineMedium,
                color = if (expression.isEmpty()) colors.onSurfaceVariant else tint,
            )
        }
        HorizontalDivider(color = if (selected) colors.primary else colors.outlineVariant)
    }
}

private val calculatorRows = listOf("÷789", "×456", "−123", "+±0.")
private val keyHeight = 48.dp
private val keyGap = 4.dp

@OptIn(ExperimentalFoundationApi::class)
@Suppress("DEPRECATION")
@Composable
internal fun MovementAmountKeypad(
    canApply: Boolean, onKey: (Char) -> Unit, onBackspace: () -> Unit, onPaste: (String) -> Unit,
    onApply: () -> Unit, onTemplates: (() -> Unit)? = null,
) {
    val text = uiStrings()
    val clipboard = LocalClipboardManager.current
    val separators = LocalMoneyFormat.current.separators
    val descriptions = mapOf(
        '÷' to Strings.string.movement_key_divide, '×' to Strings.string.movement_key_multiply,
        '−' to Strings.string.movement_key_subtract, '+' to Strings.string.movement_key_add,
        '±' to Strings.string.movement_key_sign, '.' to Strings.string.movement_key_decimal,
    )
    Surface(color = MaterialTheme.colorScheme.surfaceContainerHigh, shape = RoundedCornerShape(16.dp)) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(keyGap)) {
            Column(Modifier.weight(4f), verticalArrangement = Arrangement.spacedBy(keyGap)) {
                calculatorRows.forEach { keys ->
                    Row(horizontalArrangement = Arrangement.spacedBy(keyGap)) {
                        keys.forEach { key ->
                            val label = if (key == '.') separators.decimal.toString() else key.toString()
                            CalculatorKey(
                                label, descriptions[key]?.let { text(it) } ?: label, Modifier.weight(1f),
                                emphasized = key in "+−×÷", onClick = { onKey(key) },
                            )
                        }
                    }
                }
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(keyGap)) {
                CalculatorKey("⌫", text(Strings.string.movement_key_backspace), Modifier.fillMaxWidth(), onClick = onBackspace)
                val paste = {
                    val raw = clipboard.getText()?.text?.trim().orEmpty()
                    if (raw.isNotEmpty()) separators.normalizeInput("", raw, signed = true)?.let(onPaste)
                    Unit
                }
                if (onTemplates == null) {
                    CalculatorKey("⎘", text(Strings.string.movement_key_paste), Modifier.fillMaxWidth(), onClick = paste)
                } else {
                    Surface(shape = RoundedCornerShape(9.dp), color = MaterialTheme.colorScheme.surfaceContainerLow) {
                        Box(
                            Modifier.fillMaxWidth().height(keyHeight).combinedClickable(
                                role = Role.Button, onClick = onTemplates, onLongClick = paste,
                                onLongClickLabel = text(Strings.string.movement_key_paste),
                            ),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(Icons.AutoMirrored.Filled.List, text(Strings.string.movement_templates))
                        }
                    }
                }
                FilledTonalButton(
                    onClick = onApply, enabled = canApply, shape = RoundedCornerShape(9.dp),
                    modifier = Modifier.fillMaxWidth().height(keyHeight * 2 + keyGap),
                    contentPadding = PaddingValues(0.dp),
                ) {
                    Icon(Icons.Default.Check, text(Strings.string.movement_key_apply))
                }
            }
        }
    }
}

@Composable
private fun CalculatorKey(
    label: String, description: String, modifier: Modifier, emphasized: Boolean = false, onClick: () -> Unit,
) {
    TextButton(
        onClick = onClick, shape = RoundedCornerShape(9.dp),
        modifier = modifier.height(keyHeight).semantics { contentDescription = description },
        contentPadding = PaddingValues(0.dp),
        colors = ButtonDefaults.textButtonColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            contentColor = if (emphasized) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
        ),
    ) {
        Text(label, style = MaterialTheme.typography.titleLarge)
    }
}
