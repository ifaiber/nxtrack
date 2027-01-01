package com.saldoclaro.accounts

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.saldoclaro.domain.model.*
import com.saldoclaro.domain.rules.*
import com.saldoclaro.ui.*
import com.saldoclaro.ui.R as Strings
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale

internal fun reconciliationDate(day: Long, locale: Locale): String =
    LocalDate.ofEpochDay(day).format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale))

@Composable
internal fun AccountReconciliationScreen(
    data: FinanceSnapshot,
    account: Account,
    onClose: () -> Unit,
    onSave: suspend (Long, Long, Long, Long, Boolean) -> ReconciliationResult,
    onAddMovement: (Long, Long) -> Unit,
    onEditMovement: (Movement) -> Unit,
    onDeleteMovement: (Movement) -> Unit,
) {
    val text = uiStrings()
    val today = today()
    val history = data.reconciliationsByAccount[account.id].orEmpty()
    val latest = history.firstOrNull()
    var day by rememberSaveable { mutableLongStateOf(today) }
    var statement by rememberSaveable { mutableStateOf<Long?>(null) }
    var choosingDate by rememberSaveable { mutableStateOf(false) }
    var choosingAmount by rememberSaveable { mutableStateOf(false) }
    var confirmingBalance by rememberSaveable { mutableStateOf<Long?>(null) }
    var showHistory by rememberSaveable { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<Int?>(null) }
    val scope = rememberCoroutineScope()
    val amount = statement
    val validDate = day <= today && (latest == null || day >= latest.day)
    val balance = remember(data, account, day) { data.balanceAt(account, day) }
    val difference = amount?.let { reconciliationDifference(balance, it) }
    val movements = remember(data.movements, account.id, latest?.day, day) {
        data.movements.filter {
            it.day in (latest?.day ?: Long.MIN_VALUE)..day &&
                (it.accountId == account.id || it.destinationId == account.id)
        }
    }

    fun save(statementMinor: Long, expectedBalance: Long, applyAdjustment: Boolean) {
        if (saving) return
        saving = true
        error = null
        scope.launch {
            try {
                when (onSave(account.id, day, statementMinor, expectedBalance, applyAdjustment)) {
                    ReconciliationResult.SAVED -> onClose()
                    ReconciliationResult.BALANCE_CHANGED -> error = Strings.string.reconcile_balance_changed
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                error = Strings.string.reconcile_save_failed
            } finally {
                saving = false
            }
        }
    }

    BackHandler { if (!saving) onClose() }
    ListPage(text(Strings.string.reconcile_title), account.name, onBack = { if (!saving) onClose() }) {
        item {
            Panel {
                OutlinedButton(onClick = { choosingDate = true }, enabled = !saving, modifier = Modifier.fillMaxWidth()) {
                    Text(text(Strings.string.reconcile_date, reconciliationDate(day, text.locale)))
                }
                OutlinedButton(onClick = { choosingAmount = true }, enabled = !saving, modifier = Modifier.fillMaxWidth()) {
                    Text(if (amount == null) text(Strings.string.reconcile_enter_balance)
                        else text(Strings.string.reconcile_entered_balance, money(amount, account.currency)))
                }
                AmountRow(text(Strings.string.reconcile_recorded_balance), money(balance, account.currency))
                if (amount != null) AmountRow(text(Strings.string.reconcile_statement_balance), money(amount, account.currency))
                if (difference != null) {
                    AmountRow(text(Strings.string.reconcile_difference), money(difference, account.currency))
                    Text(text(if (difference == 0L) Strings.string.reconcile_matches else Strings.string.reconcile_review_hint),
                        style = MaterialTheme.typography.bodySmall)
                }
                val message = when {
                    !validDate -> Strings.string.reconcile_invalid_date
                    amount != null && difference == null -> Strings.string.reconcile_invalid_amount
                    else -> error
                }
                if (message != null) Text(text(message), color = MaterialTheme.colorScheme.error)
                if (amount != null && difference != null) {
                    if (difference == 0L) {
                        Button(onClick = { save(amount, balance, false) }, enabled = !saving && validDate) {
                            Text(text(Strings.string.reconcile_save))
                        }
                    } else {
                        OutlinedButton(onClick = { confirmingBalance = balance }, enabled = !saving && validDate) {
                            Text(text(Strings.string.reconcile_apply_adjustment))
                        }
                    }
                }
            }
        }
        if (latest != null) item {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(text(Strings.string.reconcile_last, reconciliationDate(latest.day, text.locale)),
                    Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                TextButton(onClick = { showHistory = !showHistory }) {
                    Text(text(if (showHistory) Strings.string.reconcile_hide_history else Strings.string.reconcile_show_history))
                }
            }
        }
        if (showHistory) items(history, key = { "reconciliation-${it.id}" }) { entry ->
            Panel {
                Text(reconciliationDate(entry.day, text.locale), style = MaterialTheme.typography.titleSmall)
                AmountRow(text(Strings.string.reconcile_statement_balance), money(entry.statementMinor, account.currency))
                AmountRow(text(Strings.string.reconcile_adjustment), money(entry.adjustmentMinor, account.currency))
            }
        }
        item {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(text(Strings.string.reconcile_review_movements), Modifier.weight(1f),
                    style = MaterialTheme.typography.titleMedium)
                TextButton(onClick = { onAddMovement(account.id, day) }, enabled = validDate && !saving) {
                    Text(text(Strings.string.reconcile_add_movement))
                }
            }
            if (movements.isEmpty()) Text(text(Strings.string.reconcile_no_movements))
        }
        items(movements, key = Movement::id) { movement ->
            val delta = when {
                movement.destinationId == account.id -> movement.receivedMinor ?: 0L
                movement.type == MovementType.INCOME -> movement.amountMinor
                else -> -movement.amountMinor
            }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f).heightIn(min = 48.dp).clickable(enabled = !saving, role = Role.Button) {
                    onEditMovement(movement)
                }, verticalArrangement = Arrangement.Center) {
                    AmountRow(text.movementTitle(data, movement), money(delta, account.currency))
                    Text(reconciliationDate(movement.day, text.locale), style = MaterialTheme.typography.bodySmall)
                    if (movement.note.isNotBlank()) Text(movement.note, style = MaterialTheme.typography.bodySmall)
                }
                ActionMenu(text(Strings.string.reconcile_movement_options)) { close ->
                    ActionMenuItem(text(Strings.string.copy_editar), close) { if (!saving) onEditMovement(movement) }
                    ActionMenuItem(text(Strings.string.copy_eliminar), close) { if (!saving) onDeleteMovement(movement) }
                }
            }
        }
    }

    if (choosingDate) DateSelectDialog(day, { choosingDate = false },
        title = text(Strings.string.reconcile_pick_date), earliestDay = latest?.day?.coerceAtMost(today),
        applyLabel = text(Strings.string.copy_aplicar), latestDay = today,
    ) {
        day = it
        error = null
        choosingDate = false
    }
    if (choosingAmount) AccountAmountSheet(text(Strings.string.reconcile_statement_balance), amount ?: 0L,
        account.currency, signed = true, onClose = { choosingAmount = false }, loan = account.isLoan,
    ) {
        statement = it
        error = null
        choosingAmount = false
    }
    val expected = confirmingBalance
    val confirmedDifference = if (expected != null && amount != null) reconciliationDifference(expected, amount) else null
    if (expected != null && amount != null && confirmedDifference != null) {
        AlertDialog(
            onDismissRequest = { confirmingBalance = null },
            title = { Text(text(Strings.string.reconcile_apply_adjustment)) },
            text = { Text(text(Strings.string.reconcile_confirm, money(confirmedDifference, account.currency),
                reconciliationDate(day, text.locale))) },
            confirmButton = {
                TextButton(onClick = {
                    confirmingBalance = null
                    save(amount, expected, true)
                }) { Text(text(Strings.string.reconcile_apply_adjustment)) }
            },
            dismissButton = {
                TextButton(onClick = { confirmingBalance = null }) { Text(text(Strings.string.copy_cancelar)) }
            },
        )
    }
}
