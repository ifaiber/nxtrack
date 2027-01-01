package com.saldoclaro.accounts

import com.saldoclaro.ui.R as Strings
import com.saldoclaro.ui.uiStrings

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.clickable
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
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
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import kotlin.math.absoluteValue

@Composable
fun AccountsScreen(
    data: FinanceSnapshot,
    mainCurrency: CurrencyCode,
    liquidity: LiquidityProjection?,
    cycle: MonthCycle,
    onBack: () -> Unit,
    onSave: suspend (Account, Long?) -> Unit,
    onEnableLiquidityAlerts: (() -> Unit)?,
    onArchive: (Account, Boolean) -> Unit,
    onReconcile: suspend (Long, Long, Long, Long, Boolean) -> ReconciliationResult,
    onAddMovement: (Long, Long) -> Unit,
    onEditMovement: (Movement) -> Unit,
    onDeleteMovement: (Movement) -> Unit,
    onAddLoanMovement: (Long, Boolean) -> Unit,
    suggestAppearance: (suspend (String) -> List<IconSuggestion>)? = null,
) {
    val text = uiStrings()
    var overviewId by rememberSaveable { mutableStateOf<Long?>(null) }
    var adding by rememberSaveable { mutableStateOf(false) }
    var editingId by rememberSaveable { mutableStateOf<Long?>(null) }
    var reconcilingId by rememberSaveable { mutableStateOf<Long?>(null) }
    val reconciling = data.accountById[reconcilingId]?.takeUnless(Account::archived)
    if (reconciling != null) {
        key(reconciling.id) {
            AccountReconciliationScreen(data, reconciling, { reconcilingId = null },
                onReconcile, onAddMovement, onEditMovement, onDeleteMovement)
        }
        return
    }
    val editing = data.accountById[editingId]
    if (adding || editing != null) {
        key(editingId) {
            val projection = editing?.let { liquidity?.byAccount?.get(it.id) }
            AccountEditor(editing, projection?.currentMinor ?: editing?.let { account ->
                data.balanceAt(account, today())
            } ?: 0L, mainCurrency, liquidity?.closingDay, projection, onEnableLiquidityAlerts,
                onClose = { adding = false; editingId = null }, onSave = onSave, suggestAppearance = suggestAppearance)
        }
        return
    }

    Page(text(Strings.string.copy_cuentas), text(Strings.string.copy_saldos_y_tarjetas), onBack = onBack,
        actions = { AddAction(text(Strings.string.copy_nueva_cuenta)) { adding = true } }
    ) {
        if (data.accounts.isEmpty()) Panel { Text(text(Strings.string.copy_crea_tu_primera_cuenta_para_empezar_a_registrar_movimientos)) }
        val accounts = data.accounts.sortedBy(Account::isLoan)
        val firstLoan = accounts.firstOrNull(Account::isLoan)
        accounts.forEach { account ->
            if (account == firstLoan) Text(text(Strings.string.loan_group), style = MaterialTheme.typography.titleMedium)
            val projection = liquidity?.byAccount?.get(account.id)
            val balance = projection?.currentMinor ?: data.balanceAt(account, today())
            Panel {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Row(
                        Modifier.weight(1f).heightIn(min = 48.dp).clickable(role = Role.Button) { overviewId = account.id },
                        horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically
                    ) {
                        FinanceIcon(account.icon ?: account.type.defaultIcon, account.iconColor)
                        Column {
                            Text(account.name, style = MaterialTheme.typography.titleMedium)
                            Text("${text.label(account.type)} · ${account.currency.name}" +
                                if (account.archived) text(Strings.string.archived_suffix) else "", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                    ActionMenu(text(Strings.string.account_options, account.name)) { close ->
                        ActionMenuItem(text(Strings.string.copy_editar), close) { editingId = account.id }
                        if (!account.archived) {
                            ActionMenuItem(text(Strings.string.reconcile_title), close) { reconcilingId = account.id }
                        }
                        ActionMenuItem(text(if (account.archived) Strings.string.copy_reactivar else Strings.string.copy_archivar), close) {
                            onArchive(account, !account.archived)
                        }
                    }
                }
                if (account.isLoan) {
                    AmountRow(text(loanSide(balance)), money(balance.absoluteValue, account.currency))
                } else {
                    Text(money(balance, account.currency), Modifier.align(Alignment.End), style = MaterialTheme.typography.titleMedium)
                }
                if (account.creditLimitMinor > 0L && account.type == AccountType.CREDIT) {
                    val available = account.availableCredit(balance)
                    AmountRow(text(Strings.string.copy_cupo_disponible), money(available.coerceAtLeast(0L), account.currency))
                    if (available < 0L) AmountRow(text(Strings.string.copy_cupo_excedido), money(-available, account.currency), MaterialTheme.expenseColor)
                }
                data.creditCardStatement(account, LocalDate.now())?.let { CreditCardSummary(it, account.currency) }
                savingsGoal(account, balance, LocalDate.now())?.let { SavingsGoalProgress(it, account.currency) }
                if (projection != null) {
                    ProjectedBalance(projection, account.currency, requireNotNull(liquidity).closingDay)
                    LiquidityWarning(projection, account.currency, onEnableLiquidityAlerts)
                }
                data.reconciliationsByAccount[account.id]?.firstOrNull()?.let {
                    Text(text(Strings.string.reconcile_last, reconciliationDate(it.day, text.locale)),
                        style = MaterialTheme.typography.bodySmall)
                }
                if (account.details.isNotBlank()) Text(account.details, style = MaterialTheme.typography.bodySmall)

            }
        }
    }
    data.accountById[overviewId]?.let { account ->
        AccountOverview(data, account, cycle, LocalDate.now(),
            onClose = { overviewId = null },
            onEdit = { editingId = account.id },
            onAddMovement = { overviewId = null; onAddMovement(account.id, today()) },
            onAddLoanMovement = { lent -> overviewId = null; onAddLoanMovement(account.id, lent) },
        )
    }
}

private enum class AmountField { BALANCE, LIMIT, GOAL }

private fun loanSide(balance: Long): Int = if (balance < 0L) Strings.string.loan_i_owe else Strings.string.loan_owes_me

@Composable
fun AccountEditor(
    account: Account?, storedBalance: Long, mainCurrency: CurrencyCode, closingDay: LocalDate?,
    projection: AccountProjection?, onEnableLiquidityAlerts: (() -> Unit)?,
    onClose: () -> Unit, onSave: suspend (Account, Long?) -> Unit,
    suggestAppearance: (suspend (String) -> List<IconSuggestion>)?,
) {
    val text = uiStrings()
    var name by rememberSaveable { mutableStateOf(account?.name.orEmpty()) }
    var credit by rememberSaveable { mutableStateOf(account?.type == AccountType.CREDIT) }
    var loan by rememberSaveable { mutableStateOf(account?.isLoan == true) }
    var currency by rememberSaveable { mutableStateOf(account?.currency ?: mainCurrency) }
    var balanceOverride by rememberSaveable { mutableStateOf<Long?>(null) }
    var limit by rememberSaveable { mutableLongStateOf(account?.creditLimitMinor ?: 0L) }
    var details by rememberSaveable { mutableStateOf(account?.details.orEmpty()) }
    var goal by rememberSaveable { mutableLongStateOf(account?.goalMinor ?: 0L) }
    var goalDay by rememberSaveable { mutableStateOf(account?.goalDay) }
    var choosingGoalDay by rememberSaveable { mutableStateOf(false) }
    // 0 stands for a day that is not set.
    var statementDay by rememberSaveable { mutableIntStateOf(account?.statementDay ?: 0) }
    var paymentDay by rememberSaveable { mutableIntStateOf(account?.paymentDay ?: 0) }
    var amountField by rememberSaveable { mutableStateOf<AmountField?>(null) }
    var icon by rememberSaveable { mutableStateOf(account?.icon) }
    var iconColor by rememberSaveable { mutableStateOf(account?.iconColor) }
    var choosingAppearance by rememberSaveable { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    var error by rememberSaveable { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    val regularType = account?.type?.takeUnless { it == AccountType.CREDIT } ?: AccountType.BANK
    val type = when {
        loan -> AccountType.LOAN
        credit -> AccountType.CREDIT
        else -> regularType
    }
    val balance = balanceOverride ?: storedBalance
    val available = if (credit) limit + balance else balance
    val accent = when {
        available < 0L -> MaterialTheme.expenseColor
        available > 0L -> MaterialTheme.incomeColor
        else -> MaterialTheme.colorScheme.onSurface
    }

    fun save() {
        if (saving || name.isBlank() || name.trim().length > 50) return
        saving = true
        error = null
        scope.launch {
            try {
                onSave(Account(
                    id = account?.id ?: 0L, name = name, type = type, currency = currency,
                    openingMinor = account?.openingMinor ?: 0L, archived = account?.archived ?: false,
                    creditLimitMinor = if (credit) limit else 0L, details = details,
                    icon = icon, iconColor = iconColor,
                    goalMinor = if (credit || loan) 0L else goal,
                    goalDay = goalDay.takeUnless { credit || loan || goal == 0L },
                    statementDay = statementDay.takeIf { credit && it > 0 },
                    paymentDay = paymentDay.takeIf { credit && it > 0 }
                ), balanceOverride)
                onClose()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (invalid: IllegalArgumentException) {
                error = text.errorMessage(invalid, text(Strings.string.copy_revisa_los_datos_de_la_cuenta))
            } catch (_: Exception) {
                error = text(Strings.string.copy_no_se_pudo_guardar_la_cuenta_intenta_de_nuevo)
            } finally {
                saving = false
            }
        }
    }

    BackHandler { if (!saving) onClose() }
    val title = if (account == null) text(Strings.string.copy_nueva_cuenta) else text(Strings.string.copy_editar_cuenta)
    Page(toolbar = {
        FormHeader(title, onClose, ::save, enabled = name.isNotBlank() && name.trim().length <= 50,
            busy = saving, backLabel = text(Strings.string.copy_cancelar))
    }) {
        error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        // An existing account never becomes a loan, and a loan never becomes something else.
        if (account == null) {
            AccountChoice(listOf(text(Strings.string.copy_regular), text(Strings.string.copy_credito),
                text(Strings.string.account_type_loan)), if (loan) 2 else if (credit) 1 else 0) {
                credit = it == 1
                loan = it == 2
            }
        } else if (!loan) {
            AccountChoice(text(Strings.string.copy_regular), text(Strings.string.copy_credito), credit) { credit = it }
        }
        if (loan) Text(text(Strings.string.loan_help), style = MaterialTheme.typography.bodySmall)
        Panel {
            OutlinedTextField(name, { name = it.take(50) }, Modifier.fillMaxWidth(),
                label = { Text(text(Strings.string.copy_nombre)) }, singleLine = true)
            IconAppearanceButton(icon ?: type.defaultIcon, iconColor) { choosingAppearance = true }
            if (account == null) {
                Picker(text(Strings.string.copy_moneda), CurrencyCode.entries, currency, { currencyLabel(it, text) }) { currency = it }
            } else {
                AmountRow(text(Strings.string.copy_moneda), currencyLabel(currency, text))
            }
        }
        Panel {
            val shown = if (loan) balance.absoluteValue else balance
            val status = when {
                loan -> loanSide(balance)
                balance < 0L -> Strings.string.copy_deuda
                else -> Strings.string.copy_disponible
            }
            AmountButton(text(Strings.string.copy_saldo_actual), money(shown, currency), text(status)) {
                amountField = AmountField.BALANCE
            }
            if (credit) {
                AmountButton(text(Strings.string.copy_limite_de_credito), money(limit, currency)) { amountField = AmountField.LIMIT }
            }
        }
        Surface(
            Modifier.fillMaxWidth(), shape = RoundedCornerShape(18.dp),
            color = accent.copy(alpha = 0.11f)
        ) {
            Column(Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
                val label = when {
                    loan -> text(loanSide(balance))
                    credit && available < 0L -> text(Strings.string.copy_cupo_excedido)
                    credit -> text(Strings.string.copy_cupo_disponible)
                    else -> text(Strings.string.copy_saldo_disponible)
                }
                val shown = if (loan || credit && available < 0L) available.absoluteValue else available
                AmountRow(label, money(shown, currency), accent)
            }
        }
        if (credit) {
            Panel {
                val days = remember { (0..31).toList() }
                val label = { day: Int -> if (day == 0) text(Strings.string.card_day_not_set) else day.toString() }
                Picker(text(Strings.string.card_statement_day), days, statementDay, label) { statementDay = it; error = null }
                Picker(text(Strings.string.card_payment_day), days, paymentDay, label) { paymentDay = it; error = null }
                Text(text(Strings.string.card_estimate_note), style = MaterialTheme.typography.bodySmall)
            }
        }
        if (!credit && !loan) {
            Panel {
                AmountButton(text(Strings.string.savings_goal_title),
                    if (goal > 0L) money(goal, currency) else text(Strings.string.savings_goal_none)) {
                    amountField = AmountField.GOAL
                }
                if (goal > 0L) {
                    val date = remember(text.locale) { DateTimeFormatter.ofPattern("d MMM yyyy", text.locale) }
                    AmountButton(text(Strings.string.savings_goal_date),
                        goalDay?.let { date.format(LocalDate.ofEpochDay(it)) } ?: text(Strings.string.savings_goal_no_date)) {
                        choosingGoalDay = true
                    }
                    if (goalDay != null) {
                        TextButton(onClick = { goalDay = null; error = null }) {
                            Text(text(Strings.string.savings_goal_remove_date))
                        }
                    }
                    val preview = Account(name = name, type = type, currency = currency, openingMinor = 0L,
                        goalMinor = goal, goalDay = goalDay)
                    savingsGoal(preview, balance, LocalDate.now())?.let { SavingsGoalProgress(it, currency) }
                }
            }
        }
        if (projection != null && closingDay != null) {
            Panel {
                ProjectedBalance(projection, currency, closingDay)
                LiquidityWarning(projection, currency, onEnableLiquidityAlerts)
                BalanceTimeline(projection)
            }
        }
        OutlinedTextField(details, { details = it.take(500) }, Modifier.fillMaxWidth(),
            label = { Text(text(Strings.string.copy_detalles_opcionales)) }, minLines = 2, maxLines = 4)
    }

    if (choosingAppearance) {
        IconAppearanceDialog(icon ?: type.defaultIcon, iconColor, { choosingAppearance = false }, name, suggestAppearance) { selected, background ->
            icon = selected.takeUnless { it == type.defaultIcon }
            iconColor = background
            choosingAppearance = false
        }
    }

    if (choosingGoalDay) {
        DateSelectDialog(goalDay ?: today(), { choosingGoalDay = false }, title = text(Strings.string.savings_goal_date),
            earliestDay = today()) {
            goalDay = it
            choosingGoalDay = false
            error = null
        }
    }

    amountField?.let { field ->
        key(field) {
            val signed = field == AmountField.BALANCE
            AccountAmountSheet(
                title = text(when (field) {
                    AmountField.BALANCE -> Strings.string.copy_saldo_actual
                    AmountField.LIMIT -> Strings.string.copy_limite_de_credito
                    AmountField.GOAL -> Strings.string.savings_goal_title
                }),
                original = when (field) {
                    AmountField.BALANCE -> balance
                    AmountField.LIMIT -> limit
                    AmountField.GOAL -> goal
                },
                currency = currency, signed = signed, loan = loan,
                onClose = { amountField = null },
                negativeError = if (field == AmountField.GOAL) Strings.string.savings_goal_negative
                    else Strings.string.copy_el_limite_de_credito_debe_ser_cero_o_positivo,
            ) {
                when (field) {
                    AmountField.BALANCE -> if (it != balance) balanceOverride = it
                    AmountField.LIMIT -> limit = it
                    AmountField.GOAL -> goal = it
                }
                amountField = null
                error = null
            }
        }
    }
}

private fun currencyLabel(currency: CurrencyCode, text: UiStrings): String = when (currency) {
    CurrencyCode.COP -> text(Strings.string.copy_cop_peso_colombiano)
    CurrencyCode.USD -> text(Strings.string.copy_usd_short)
}

@Composable
private fun AmountButton(label: String, value: String, status: String? = null, onClick: () -> Unit) {
    Surface(
        onClick = onClick, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant
    ) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(label, style = MaterialTheme.typography.labelLarge)
            AmountRow(status.orEmpty(), value)
        }
    }
}

@Composable
internal fun AccountChoice(first: String, second: String, selectedSecond: Boolean, onSelect: (Boolean) -> Unit) {
    AccountChoice(listOf(first, second), if (selectedSecond) 1 else 0) { onSelect(it == 1) }
}

@Composable
private fun AccountChoice(options: List<String>, selectedIndex: Int, onSelect: (Int) -> Unit) {
    Row(Modifier.fillMaxWidth().selectableGroup(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEachIndexed { index, label ->
            val selected = selectedIndex == index
            val shape = RoundedCornerShape(14.dp)
            Surface(
                Modifier.weight(1f).selectable(selected, role = Role.RadioButton) { onSelect(index) },
                shape = shape,
                color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant
            ) {
                Box(Modifier.heightIn(min = 48.dp), contentAlignment = Alignment.Center) {
                    Text(label, style = MaterialTheme.typography.labelLarge)
                }
            }
        }
    }
}
