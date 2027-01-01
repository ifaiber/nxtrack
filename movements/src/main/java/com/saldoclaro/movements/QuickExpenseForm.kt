package com.saldoclaro.movements

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.dp
import androidx.compose.ui.text.style.TextOverflow
import com.saldoclaro.domain.model.*
import com.saldoclaro.domain.rules.*
import com.saldoclaro.ui.*
import com.saldoclaro.ui.R as Strings
import java.time.LocalDate
import java.time.LocalDateTime
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

@Composable
fun QuickExpenseForm(
    data: FinanceSnapshot,
    currency: CurrencyCode,
    onClose: () -> Unit,
    onSave: suspend (Movement) -> Unit,
) {
    val text = uiStrings()
    val date = LocalDate.now()
    val choices = remember(data, currency, date) { data.quickExpenseOptions(currency, date) }
    var accountId by rememberSaveable { mutableStateOf<Long?>(null) }
    var categoryId by rememberSaveable { mutableStateOf<String?>(null) }
    var amount by rememberSaveable { mutableStateOf("") }
    var note by rememberSaveable { mutableStateOf("") }
    var showNote by rememberSaveable { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val account = choices.accounts.find { it.id == accountId } ?: choices.preferredAccount
    val selected = choices.categories.find { it.id == categoryId }
    val categoryPath = data.categoryPath(selected?.id)
    val minor = parseMinor(amount)?.takeIf { it > 0 }
    val keyboard = LocalSoftwareKeyboardController.current
    val scope = rememberCoroutineScope()
    val available = account != null && choices.categories.isNotEmpty()

    fun save() {
        if (saving || account == null || selected == null || minor == null || categoryPath.isEmpty()) return
        val now = LocalDateTime.now()
        val expense = Movement(
            type = MovementType.EXPENSE, accountId = account.id, amountMinor = minor,
            category = categoryPath.first().id, subcategory = selected.id.takeIf { categoryPath.size > 1 },
            note = note, day = now.toLocalDate().toEpochDay(), minuteOfDay = now.hour * 60 + now.minute,
        )
        saving = true
        error = null
        scope.launch {
            try {
                onSave(expense)
                keyboard?.hide()
                onClose()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (invalid: IllegalArgumentException) {
                error = text.errorMessage(invalid, text(Strings.string.copy_revisa_los_datos_e_intentalo_de_nuevo))
            } catch (_: Exception) {
                error = text(Strings.string.copy_no_se_pudo_guardar_el_cambio_intentalo_de_nuevo)
            } finally {
                saving = false
            }
        }
    }

    BackHandler(enabled = saving) {}
    Column(Modifier.fillMaxWidth().dismissKeyboardOnBackgroundTap()) {
        FormHeader(text(Strings.string.quick_expense), onClose, if (available) ::save else null,
            enabled = available && minor != null && selected != null, busy = saving)
        Column(
            Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)
                .padding(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            when {
                account == null -> Text(text(Strings.string.quick_expense_no_accounts))
                choices.categories.isEmpty() -> Text(text(Strings.string.copy_crea_una_categoria_activa_para_registrar_este_movimiento))
                else -> {
                    val requester = remember { FocusRequester() }
                    val window = LocalWindowInfo.current
                    MoneyField(text(Strings.string.amount_currency, account.currency.name), amount, { amount = it },
                        textStyle = MaterialTheme.typography.headlineSmall, modifier = Modifier.focusRequester(requester))
                    LaunchedEffect(Unit) {
                        snapshotFlow { window.isWindowFocused }.first { it }
                        requester.requestFocus()
                        keyboard?.show()
                    }
                    if (choices.frequentCategories.isNotEmpty()) {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(choices.frequentCategories, key = Category::id) { option ->
                                FilterChip(
                                    selected = selected?.id == option.id,
                                    onClick = { categoryId = option.id },
                                    label = { Text(option.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                    modifier = Modifier.widthIn(max = 168.dp),
                                )
                            }
                        }
                    }
                    Picker(text(Strings.string.copy_categoria), choices.categories, selected,
                        { option -> data.categoryPath(option.id).joinToString(" › ") { it.name } }) { categoryId = it.id }
                    Picker(text(Strings.string.copy_cuenta), choices.accounts, account,
                        { "${it.name} · ${it.currency.name}" }) { accountId = it.id }
                    if (showNote) {
                        OutlinedTextField(note, { note = it }, Modifier.fillMaxWidth(),
                            label = { Text(text(Strings.string.copy_nota_opcional)) }, maxLines = 2)
                    } else {
                        TextButton(onClick = { showNote = true }) { Text(text(Strings.string.copy_nota_opcional)) }
                    }
                }
            }
        }
    }
}
