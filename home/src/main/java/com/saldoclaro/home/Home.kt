package com.saldoclaro.home

import com.saldoclaro.ui.R as Strings
import com.saldoclaro.ui.uiStrings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.saldoclaro.domain.model.*
import com.saldoclaro.domain.rules.*
import com.saldoclaro.ui.*
import java.time.LocalDate
import java.time.format.DateTimeFormatter

@Composable
fun HomeScreen(
    data: FinanceSnapshot, mainCurrency: CurrencyCode, layout: HomeLayout, cycle: MonthCycle, recurrence: RecurringState?,
    liquidity: LiquidityProjection?, onAccounts: () -> Unit, onAccount: (Long) -> Unit, onBudgets: () -> Unit, onBudget: (Long) -> Unit,
    onReports: () -> Unit,
    onEditSections: () -> Unit, pendingContent: @Composable () -> Unit, actions: @Composable () -> Unit,
) {
    val text = uiStrings()
    val today = LocalDate.now()
    val month = cycle.monthContaining(today)
    val period = cycle.window(month)
    var chartCurrency by rememberSaveable(mainCurrency) { mutableStateOf(mainCurrency) }
    val active = remember(data.accounts) { data.accounts.filterNot(Account::archived) }
    // Loans are not the user's money: they stay out of the total and of the account list.
    val own = remember(active) { active.filterNot(Account::isLoan) }
    val currencies = remember(data.accounts, mainCurrency) {
        (data.accounts.map(Account::currency) + mainCurrency).distinct().sortedBy { it != mainCurrency }
    }
    Page(text(Strings.string.copy_tu_dinero), cycle.periodLabel(month), actions = actions) {
        pendingContent()
        layout.visible.forEach { section ->
            key(section) {
                when (section) {
                    HomeSection.BALANCE -> {
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(24.dp),
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.primaryContainer,
                                contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        ) {
                            Column(Modifier.padding(22.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                                Text(text(Strings.string.copy_saldo_neto_por_moneda), style = MaterialTheme.typography.labelLarge)
                                if (own.isEmpty()) Text(text(Strings.string.copy_sin_cuentas_activas), style = MaterialTheme.typography.headlineSmall)
                                own.groupBy(Account::currency).entries.sortedBy { it.key != mainCurrency }.forEach { (currency, accounts) ->
                                    Text(money(accounts.sumOf { liquidity?.byAccount?.get(it.id)?.currentMinor ?: data.balanceAt(it, today.toEpochDay()) }, currency), style = MaterialTheme.typography.headlineMedium)
                                    liquidity?.closingByCurrency?.get(currency)?.let { closing ->
                                        AmountRow(text(Strings.string.liquidity_projected), money(closing, currency))
                                    }
                                }
                                data.loanTotals(today).entries.sortedBy { it.key != mainCurrency }.forEach { (currency, loans) ->
                                    if (loans.owedToMeMinor != 0L) {
                                        AmountRow(text(Strings.string.loan_owed_to_me_total), money(loans.owedToMeMinor, currency))
                                    }
                                    if (loans.iOweMinor != 0L) {
                                        AmountRow(text(Strings.string.loan_i_owe_total), money(loans.iOweMinor, currency))
                                    }
                                }
                            }
                        }
                    }
                    HomeSection.ACCOUNTS -> {
                        Panel {
                            PanelLink(text(Strings.string.copy_cuentas), text(if (active.isEmpty()) Strings.string.copy_crear_una_cuenta else Strings.string.copy_administrar_cuentas), onAccounts)
                            if (active.isEmpty()) Text(text(Strings.string.copy_agrega_una_cuenta_para_registrar_tus_movimientos))
                            own.take(4).forEach { account ->
                                Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable { onAccount(account.id) },
                                    horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically
                                ) {
                                    FinanceIcon(account.icon ?: account.type.defaultIcon, account.iconColor, size = 30.dp)
                                    Column(Modifier.weight(1f)) {
                                        val projection = liquidity?.byAccount?.get(account.id)
                                        AmountRow(account.name, money(projection?.currentMinor ?: data.balanceAt(account, today.toEpochDay()), account.currency))
                                        projection?.let {
                                            AmountRow(text(Strings.string.liquidity_projected), money(it.closingMinor, account.currency))
                                        }
                                        data.creditCardStatement(account, today)?.takeIf { it.dueMinor > 0L }?.let { statement ->
                                            val overdue = statement.status == CardPaymentStatus.OVERDUE
                                            val date = DateTimeFormatter.ofPattern("d MMM", text.locale)
                                                .format(LocalDate.ofEpochDay(statement.dueDay))
                                            Text(
                                                text(if (overdue) Strings.string.card_home_overdue else Strings.string.card_home_due,
                                                    money(statement.dueMinor, account.currency), date),
                                                color = if (overdue) MaterialTheme.expenseColor else MaterialTheme.colorScheme.onSurfaceVariant,
                                                style = MaterialTheme.typography.bodySmall,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                    HomeSection.CASH_FLOW -> {
                        Panel {
                            PanelLink(text(Strings.string.copy_flujo_del_mes), text(Strings.string.copy_ver_analisis), onReports)
                            val flows = remember(data, period, currencies) {
                                currencies.associateWith { currency ->
                                    data.dailyCashFlow(period, currency).fold(DailyFlow(), DailyFlow::plus)
                                }
                            }
                            if (flows.values.all { it == DailyFlow() }) Text(text(Strings.string.copy_aun_no_hay_ingresos_ni_gastos_este_mes))
                            flows.forEach { (currency, flow) ->
                                if (flow != DailyFlow()) {
                                    AmountRow(text(Strings.string.income_currency, currency.name), money(flow.income, currency), MaterialTheme.incomeColor)
                                    AmountRow(text(Strings.string.expenses_currency, currency.name), money(flow.expense, currency), MaterialTheme.expenseColor)
                                }
                            }
                        }
                    }
                    HomeSection.CATEGORIES -> {
                        CategoryChart(data, chartCurrency, month, cycle, onCurrencyChange = { chartCurrency = it }, offerAllTime = true)
                    }
                    HomeSection.BUDGETS -> {
                        Panel {
                            PanelLink(text(Strings.string.copy_presupuestos), text(if (data.budgets.isEmpty()) Strings.string.copy_crear_presupuesto else Strings.string.copy_ver_presupuestos), onBudgets)
                            if (data.budgets.isEmpty()) Text(text(Strings.string.copy_fija_un_limite_y_elige_que_gastos_seguir))
                            data.budgets.take(3).forEach { budget ->
                                val window = budget.window(today, cycle = cycle)
                                val progress = rememberBudgetProgress(data, budget, window, today, recurrence)
                                Column(
                                    Modifier.fillMaxWidth().clickable(onClickLabel = text(Strings.string.copy_ver_seguimiento)) { onBudget(budget.id) }
                                        .padding(vertical = 6.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    AmountRow(budget.name, money(budget.limitMinor - progress.spentToDateMinor, budget.currency))
                                    BudgetPaceBar(progress.spentToDateMinor, budget.limitMinor, progress.pace)
                                    progress.dailyAvailability?.let { BudgetDailyBadge(it, budget.currency) }
                                }
                            }
                        }
                    }
                }
            }
        }
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            OutlinedButton(onClick = onEditSections) { Text(text(Strings.string.copy_editar_secciones)) }
        }
    }
}
