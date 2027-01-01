package com.saldoclaro.assistant

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.unit.dp
import com.saldoclaro.domain.assistant.AssistantConnection
import com.saldoclaro.domain.assistant.AssistantCredentials
import com.saldoclaro.domain.assistant.AssistantError
import com.saldoclaro.domain.assistant.AssistantException
import com.saldoclaro.domain.assistant.AssistantService
import com.saldoclaro.domain.assistant.parseAssistantKey
import com.saldoclaro.domain.model.*
import com.saldoclaro.domain.rules.*
import com.saldoclaro.domain.assistant.*
import com.saldoclaro.ui.*
import com.saldoclaro.ui.R as Strings
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

@Composable
fun AssistantScreen(
    data: FinanceSnapshot,
    cycle: MonthCycle,
    provider: AssistantProvider,
    service: AssistantService,
    connection: AssistantConnection,
    configured: Boolean,
    onBack: () -> Unit,
    onSettings: () -> Unit,
    exportBusy: Boolean,
    onExport: () -> Unit,
    onImage: () -> Unit,
    onCreateCategory: suspend (Category) -> Unit,
    onDraft: (AssistantResult.Draft, Category?) -> Unit,
) {
    val text = uiStrings()
    val online by connection.updates.collectAsState(initial = connection.available())
    val currentData by rememberUpdatedState(data)
    val currentCycle by rememberUpdatedState(cycle)
    val scope = rememberCoroutineScope()
    var mode by remember { mutableStateOf(AssistantMode.MOVEMENT) }
    var prompt by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<Int?>(null) }
    var answer by remember { mutableStateOf<AssistantResult?>(null) }
    var creating by remember { mutableStateOf<AssistantResult.CreateCategory?>(null) }
    var pendingDraft by remember { mutableStateOf<AssistantResult.Draft?>(null) }
    var showingDetails by remember { mutableStateOf(false) }

    ListPage(text(Strings.string.assistant_title), "", onBack = onBack) {
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AssistantMode.entries.forEach { option ->
                    FilterChip(
                        selected = mode == option, enabled = !busy, onClick = {
                            mode = option
                            answer = null
                            showingDetails = false
                            message = null
                        },
                        label = { Text(text(if (option == AssistantMode.MOVEMENT) Strings.string.assistant_movement
                            else Strings.string.assistant_spending)) },
                    )
                }
            }
            if (!online) Text(text(Strings.string.assistant_offline), style = MaterialTheme.typography.bodyMedium)
            if (!configured) {
                TextButton(onClick = onSettings) { Text(text(Strings.string.assistant_configure)) }
            }
            if (mode == AssistantMode.MOVEMENT) {
                TextButton(onClick = onImage, enabled = !busy) {
                    Text(text(Strings.string.assistant_image_title))
                }
            }
            OutlinedTextField(
                prompt,
                { prompt = it.take(500) },
                Modifier.fillMaxWidth(),
                enabled = !busy,
                label = { Text(text(Strings.string.assistant_prompt)) },
                placeholder = { Text(text(if (mode == AssistantMode.MOVEMENT) Strings.string.assistant_example_movement
                    else Strings.string.assistant_example_spending)) },
                minLines = 2,
                maxLines = 5,
            )
            Text(text(Strings.string.assistant_disclosure, service.label), style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(top = 8.dp))
            Button(
                enabled = online && configured && prompt.isNotBlank() && !busy,
                onClick = {
                    val request = AssistantRequest(mode, prompt.trim(), LocalDate.now())
                    busy = true
                    message = null
                    answer = null
                    showingDetails = false
                    scope.launch {
                        try {
                            val proposal = provider.interpret(request)
                            when (val result = AssistantSkill.resolve(request.mode, proposal, currentData, currentCycle, request.today)) {
                                is AssistantResult.Clarify -> message = result.issue.message()
                                is AssistantResult.Draft -> {
                                    val suggested = result.suggestedCategory
                                    if (suggested == null) onDraft(result, null)
                                    else {
                                        pendingDraft = result
                                        creating = AssistantResult.CreateCategory(suggested, result.movement.type)
                                    }
                                }
                                is AssistantResult.CreateCategory -> creating = result
                                else -> answer = result
                            }
                        } catch (cancelled: CancellationException) {
                            throw cancelled
                        } catch (failure: AssistantException) {
                            message = failure.reason.message()
                        } catch (_: Exception) {
                            message = Strings.string.assistant_unavailable
                        } finally {
                            busy = false
                        }
                    }
                },
            ) { Text(text(if (busy) Strings.string.assistant_working else Strings.string.assistant_send)) }
            message?.let {
                Text(text(it), color = if (it == Strings.string.assistant_category_saved)
                    MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.error)
            }
        }
        (answer as? AssistantResult.Spending)?.let { result ->
            item {
                Panel {
                    Text(text(Strings.string.assistant_spending_total), style = MaterialTheme.typography.titleLarge)
                    Text(result.window.dateLabel())
                    val filters = listOfNotNull(result.category, result.account, result.currency?.name)
                    if (filters.isNotEmpty()) Text(filters.joinToString(" · "), style = MaterialTheme.typography.bodyMedium)
                    if (result.totals.isEmpty()) Text(text(Strings.string.assistant_no_expenses))
                    result.totals.entries.sortedBy { it.key.name }.forEach { (currency, amount) ->
                        AmountRow(currency.name, money(amount, currency))
                    }
                    if (result.movements.isNotEmpty()) TextButton(onClick = { showingDetails = !showingDetails }) {
                        Text(text(if (showingDetails) Strings.string.assistant_hide_movements else Strings.string.assistant_show_movements))
                    }
                }
            }
            if (showingDetails) items(result.movements, key = { "assistant-${it.id}" }) { movement ->
                val account = data.accountById[movement.accountId]
                if (account != null) {
                    Panel {
                        AmountRow(text.movementTitle(data, movement), money(movement.amountMinor, account.currency))
                        val day = LocalDate.ofEpochDay(movement.day)
                            .format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(text.locale))
                        Text("$day · ${account.name}", style = MaterialTheme.typography.bodySmall)
                        if (movement.note.isNotBlank()) Text(movement.note)
                    }
                }
            }
        }
        when (val result = answer) {
            is AssistantResult.Accounts -> {
                item { Text(text(Strings.string.copy_cuentas), style = MaterialTheme.typography.titleLarge) }
                if (result.items.isEmpty()) item { Text(text(Strings.string.assistant_empty)) }
                items(result.items, key = { "account-${it.account.id}" }) {
                    Panel {
                        AmountRow(it.account.name, money(it.balanceMinor, it.account.currency))
                        if (it.account.isLoan) Text(text(if (it.balanceMinor < 0L) Strings.string.loan_i_owe
                            else Strings.string.loan_owes_me), style = MaterialTheme.typography.bodySmall)
                        if (it.account.archived) Text(text(Strings.string.copy_archivada))
                    }
                }
            }
            is AssistantResult.Categories -> {
                item { Text(text(Strings.string.copy_categorias), style = MaterialTheme.typography.titleLarge) }
                if (result.items.isEmpty()) item { Text(text(Strings.string.assistant_empty)) }
                items(result.items) {
                    Panel {
                        AmountRow(it.path, text.label(it.type))
                        if (it.archived) Text(text(Strings.string.copy_archivada))
                    }
                }
            }
            is AssistantResult.Budgets -> {
                item { Text(text(Strings.string.copy_presupuestos), style = MaterialTheme.typography.titleLarge) }
                if (result.items.isEmpty()) item { Text(text(Strings.string.assistant_empty)) }
                items(result.items, key = { "budget-${it.budget.id}" }) {
                    Panel {
                        Text(it.budget.name, style = MaterialTheme.typography.titleMedium)
                        Text(it.window.dateLabel())
                        if (it.startsLater) Text(text(Strings.string.assistant_budget_future))
                        if (it.accounts.isNotEmpty()) Text(it.accounts.joinToString(" · "))
                        if (it.categories.isNotEmpty()) Text(it.categories.joinToString(" · "))
                        val currency = it.budget.currency
                        val remaining = it.budget.limitMinor - it.spentMinor
                        AmountRow(text(Strings.string.copy_limite), money(it.budget.limitMinor, currency))
                        AmountRow(text(Strings.string.copy_gastado), money(it.spentMinor, currency))
                        AmountRow(text(if (remaining >= 0) Strings.string.assistant_budget_left
                            else Strings.string.assistant_budget_over), money(if (remaining < 0) -remaining else remaining, currency))
                    }
                }
            }
            AssistantResult.Export -> item {
                Panel {
                    Text(text(Strings.string.assistant_export_hint))
                    Button(onClick = onExport, enabled = !exportBusy) {
                        Text(text(Strings.string.copy_exportar_respaldo))
                    }
                }
            }
            else -> Unit
        }

    }
    creating?.let { suggestion ->
        val draft = pendingDraft
        AssistantCategoryDialog(suggestion, data, draft != null, onCreateCategory,
            onClose = { creating = null; pendingDraft = null },
            onSkip = {
                creating = null
                pendingDraft = null
                if (draft != null) onDraft(draft, null)
            },
        ) { category ->
            creating = null
            pendingDraft = null
            if (draft != null) onDraft(draft.copy(movement = draft.movement.copy(category = category.id)), category)
            else message = Strings.string.assistant_category_saved
        }
    }

}

@Composable
private fun AssistantCategoryDialog(
    suggestion: AssistantResult.CreateCategory, data: FinanceSnapshot, hasDraft: Boolean,
    onCreateCategory: suspend (Category) -> Unit, onClose: () -> Unit, onSkip: () -> Unit,
    onSaved: (Category) -> Unit,
) {
    val text = uiStrings()
    val scope = rememberCoroutineScope()
    var name by remember(suggestion) { mutableStateOf(suggestion.name) }
    var busy by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    val duplicate = data.hasAssistantCategory(name, suggestion.type)
    AlertDialog(
        onDismissRequest = { if (!busy) onClose() },
        title = { Text(text(Strings.string.assistant_category_create)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(text.label(suggestion.type))
                OutlinedTextField(name, { name = it.take(50); failed = false },
                    enabled = !busy, singleLine = true, label = { Text(text(Strings.string.copy_nombre)) })
                if (duplicate || failed) Text(
                    text(if (duplicate) Strings.string.assistant_category_exists else Strings.string.assistant_category_failed),
                    color = MaterialTheme.colorScheme.error,
                )
            }
        },
        dismissButton = {
            TextButton(enabled = !busy, onClick = if (hasDraft) onSkip else onClose) {
                Text(text(if (hasDraft) Strings.string.assistant_category_skip else Strings.string.copy_cancelar))
            }
        },
        confirmButton = {
            TextButton(enabled = !busy && !duplicate && name.isNotBlank(), onClick = {
                busy = true
                failed = false
                val category = Category(name = name.trim(), type = suggestion.type, icon = CategoryIcon.GENERAL)
                scope.launch {
                    try {
                        onCreateCategory(category)
                        onSaved(category)
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (_: Exception) {
                        failed = true
                    } finally {
                        busy = false
                    }
                }
            }) { Text(text(Strings.string.copy_guardar)) }
        },
    )
}

@Composable
fun AssistantSettingsScreen(
    provider: AssistantProvider,
    connection: AssistantConnection,
    credentials: AssistantCredentials,
    configured: Boolean,
    service: AssistantService,
    onService: (AssistantService) -> Unit,
    onConfigured: (Boolean) -> Unit,
    onBack: () -> Unit,
) {
    val text = uiStrings()
    val online by connection.updates.collectAsState(initial = connection.available())
    val scope = rememberCoroutineScope()
    var keyInput by remember(service) { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var status by remember(service) { mutableStateOf<Int?>(null) }
    val candidate = parseAssistantKey(keyInput, service)

    fun perform(operation: suspend () -> Int) {
        busy = true
        status = null
        scope.launch {
            try {
                status = operation()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: AssistantException) {
                status = failure.reason.message()
            } catch (_: Exception) {
                status = Strings.string.assistant_key_storage_failed
            } finally {
                onConfigured(credentials.configured())
                busy = false
            }
        }
    }

    Page(text(Strings.string.assistant_title), onBack = onBack) {
        Panel {
            Text(text(Strings.string.assistant_provider), style = MaterialTheme.typography.titleMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AssistantService.entries.forEach { option ->
                    FilterChip(selected = option == service, enabled = !busy, onClick = { onService(option) },
                        label = { Text(option.label) })
                }
            }
            if (service == AssistantService.GEMINI) {
                Text(text(Strings.string.assistant_gemini_data), style = MaterialTheme.typography.bodySmall)
            }
            Text(text(if (configured) Strings.string.assistant_key_configured else Strings.string.assistant_key_missing))
            OutlinedTextField(
                keyInput, { keyInput = it; status = null },
                Modifier.fillMaxWidth(), enabled = !busy,
                label = { Text(text(Strings.string.assistant_api_key, service.label)) }, singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
            )
            Text(text(Strings.string.assistant_key_hint), style = MaterialTheme.typography.bodySmall)
            Button(enabled = candidate != null && !busy, onClick = {
                if (candidate != null) {
                    perform {
                        withContext(Dispatchers.IO) { credentials.save(candidate) }
                        keyInput = ""
                        Strings.string.assistant_key_saved
                    }
                }
            }) { Text(text(Strings.string.assistant_save_key)) }
            if (configured) {
                OutlinedButton(enabled = online && !busy, onClick = {
                    perform {
                        provider.testConnection()
                        Strings.string.assistant_test_ok
                    }
                }) { Text(text(Strings.string.assistant_connection_test)) }
                TextButton(enabled = !busy, onClick = {
                    perform {
                        withContext(Dispatchers.IO) { credentials.clear() }
                        keyInput = ""
                        Strings.string.assistant_key_removed
                    }
                }) { Text(text(Strings.string.assistant_remove_key)) }
            }
            if (!online) Text(text(Strings.string.assistant_offline))
            if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
            status?.let { Text(text(it)) }
        }
    }
}

private fun AssistantIssue.message(): Int = when (this) {
    AssistantIssue.DETAILS -> Strings.string.assistant_details
    AssistantIssue.ACCOUNT -> Strings.string.assistant_account
    AssistantIssue.CATEGORY -> Strings.string.assistant_category
    AssistantIssue.NO_ACCOUNTS -> Strings.string.assistant_no_accounts
    AssistantIssue.BUDGET -> Strings.string.assistant_budget_missing
    AssistantIssue.CATEGORY_EXISTS -> Strings.string.assistant_category_exists
    AssistantIssue.UNSUPPORTED -> Strings.string.assistant_unsupported
}

fun AssistantError.message(): Int = when (this) {
    AssistantError.OFFLINE -> Strings.string.assistant_offline
    AssistantError.CREDENTIAL -> Strings.string.assistant_auth_failed
    AssistantError.RATE_LIMIT -> Strings.string.assistant_limit
    AssistantError.UNAVAILABLE -> Strings.string.assistant_unavailable
    AssistantError.INVALID_RESPONSE -> Strings.string.assistant_invalid_response
    AssistantError.REQUEST_REJECTED -> Strings.string.assistant_request_rejected
    AssistantError.TIMEOUT -> Strings.string.assistant_timeout
    AssistantError.INCOMPLETE -> Strings.string.assistant_incomplete
}
