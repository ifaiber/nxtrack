package com.saldoclaro.ui

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import java.util.Locale
import com.saldoclaro.domain.model.*

class UiStrings(private val context: Context, val locale: Locale) {
    operator fun invoke(id: Int, vararg values: Any?): String =
        if (values.isEmpty()) context.getString(id) else context.getString(id, *values)

    fun quantity(id: Int, count: Int): String = context.resources.getQuantityString(id, count, count)
}

val LocalUiStrings = compositionLocalOf<UiStrings> { error("UI language was not configured") }

@Composable
fun uiStrings(): UiStrings = LocalUiStrings.current

fun UiStrings.label(value: AccountType): String = invoke(when (value) {
    AccountType.BANK -> R.string.copy_banco
    AccountType.CASH -> R.string.copy_efectivo
    AccountType.CREDIT -> R.string.copy_tarjeta
    AccountType.SAVINGS -> R.string.copy_ahorros
    AccountType.LOAN -> R.string.account_type_loan
})

fun UiStrings.label(value: MovementType): String = invoke(when (value) {
    MovementType.EXPENSE -> R.string.copy_gasto
    MovementType.INCOME -> R.string.copy_ingreso
    MovementType.TRANSFER -> R.string.copy_transferencia
})

fun UiStrings.label(value: RecurrenceMode): String = invoke(when (value) {
    RecurrenceMode.AUTOMATIC -> R.string.series_automatic
    RecurrenceMode.MANUAL -> R.string.series_manual
})

fun UiStrings.label(value: HomeSection): String = invoke(when (value) {
    HomeSection.BALANCE -> R.string.copy_saldo_total
    HomeSection.ACCOUNTS -> R.string.copy_cuentas
    HomeSection.CASH_FLOW -> R.string.copy_flujo_del_mes
    HomeSection.CATEGORIES -> R.string.copy_distribucion_por_categoria
    HomeSection.BUDGETS -> R.string.copy_presupuestos
})

fun UiStrings.label(value: CategoryIcon): String = invoke(when (value) {
    CategoryIcon.GENERAL -> R.string.copy_general
    CategoryIcon.FOOD -> R.string.copy_comida
    CategoryIcon.HOME -> R.string.copy_hogar
    CategoryIcon.SHOPPING -> R.string.copy_compras
    CategoryIcon.TRANSPORT -> R.string.copy_transporte
    CategoryIcon.HEALTH -> R.string.copy_salud
    CategoryIcon.LEISURE -> R.string.copy_ocio
    CategoryIcon.MONEY -> R.string.copy_dinero
    CategoryIcon.BANK -> R.string.copy_banco
    CategoryIcon.CASH -> R.string.copy_efectivo
    CategoryIcon.CARD -> R.string.copy_tarjeta
    CategoryIcon.SAVINGS -> R.string.copy_ahorros
    CategoryIcon.WALLET -> R.string.icon_wallet
    CategoryIcon.INSURANCE -> R.string.icon_insurance
    CategoryIcon.INVESTMENT -> R.string.icon_investment
    CategoryIcon.EMERGENCY -> R.string.icon_emergency
    CategoryIcon.RESTAURANT -> R.string.icon_restaurant
    CategoryIcon.COFFEE -> R.string.icon_coffee
    CategoryIcon.GROCERIES -> R.string.icon_groceries
    CategoryIcon.UTILITIES -> R.string.icon_utilities
    CategoryIcon.PHARMACY -> R.string.icon_pharmacy
    CategoryIcon.EDUCATION -> R.string.icon_education
    CategoryIcon.SUBSCRIPTION -> R.string.icon_subscription
    CategoryIcon.PHONE -> R.string.icon_phone
    CategoryIcon.CAR -> R.string.icon_car
    CategoryIcon.PUBLIC_TRANSIT -> R.string.icon_public_transit
    CategoryIcon.FUEL -> R.string.icon_fuel
    CategoryIcon.TRAVEL -> R.string.icon_travel
    CategoryIcon.MAINTENANCE -> R.string.icon_maintenance
    CategoryIcon.WORK -> R.string.icon_work
    CategoryIcon.FAMILY -> R.string.icon_family
    CategoryIcon.GIFTS -> R.string.icon_gifts
})

fun UiStrings.label(value: IconColor): String = invoke(when (value) {
    IconColor.TEAL -> R.string.copy_turquesa
    IconColor.BLUE -> R.string.copy_azul
    IconColor.VIOLET -> R.string.copy_violeta
    IconColor.GREEN -> R.string.copy_verde
    IconColor.ROSE -> R.string.copy_rosa
    IconColor.CORAL -> R.string.copy_coral
    IconColor.AMBER -> R.string.copy_ambar
    IconColor.SLATE -> R.string.copy_pizarra
})

fun UiStrings.label(value: BudgetUnit): String = invoke(when (value) {
    BudgetUnit.DAY -> R.string.copy_dias
    BudgetUnit.WEEK -> R.string.copy_semanas
    BudgetUnit.MONTH -> R.string.copy_meses
    BudgetUnit.YEAR -> R.string.copy_anos
})

fun UiStrings.movementTitle(data: FinanceSnapshot, movement: Movement): String =
    data.categoryById[movement.category]?.name ?: label(movement.type)

/** Rules are translated; other messages are written in Spanish and replaced by [fallback] elsewhere. */
fun UiStrings.errorMessage(error: Throwable, fallback: String): String {
    if (error is FinanceRuleException) return invoke(resourceFor(error.rule))
    return if (locale.language == "es") error.message ?: fallback else fallback
}

private fun resourceFor(rule: FinanceRule): Int = when (rule) {
    FinanceRule.MISSING_ACCOUNT -> R.string.error_missing_account
    FinanceRule.NAME_LENGTH -> R.string.error_name
    FinanceRule.SAVINGS_GOAL -> R.string.error_savings_goal
    FinanceRule.CARD_DATES -> R.string.error_card_dates
    FinanceRule.INSTALLMENTS -> R.string.error_installments
    FinanceRule.ACCOUNT_HAS_INSTALLMENTS -> R.string.error_account_has_installments
    FinanceRule.CREDIT_LIMIT -> R.string.error_credit
    FinanceRule.DETAILS_LENGTH -> R.string.error_details
    FinanceRule.KEEP_CURRENCY -> R.string.error_currency
    FinanceRule.KEEP_LOAN_TYPE -> R.string.error_keep_loan_type
    FinanceRule.OPENING_BALANCE_RANGE -> R.string.error_opening_balance
    FinanceRule.CURRENT_BALANCE -> R.string.error_balance
    FinanceRule.RECONCILIATION_DATE -> R.string.error_reconciliation_date
    FinanceRule.RECONCILIATION_AMOUNT -> R.string.error_reconciliation_amount
    FinanceRule.CONFIRM_ADJUSTMENT -> R.string.error_confirm_adjustment
    FinanceRule.ARCHIVED_ACCOUNT -> R.string.error_archived_account
    FinanceRule.REPEAT_NEW_MOVEMENT -> R.string.error_repeat_new
    FinanceRule.POSITIVE_AMOUNT -> R.string.error_positive
    FinanceRule.TIME -> R.string.error_time
    FinanceRule.SELECT_ACCOUNT -> R.string.error_select_account
    FinanceRule.TRANSFER_DESTINATION -> R.string.error_transfer
    FinanceRule.ARCHIVED_DESTINATION -> R.string.error_archived_destination
    FinanceRule.ACTIVE_CATEGORY -> R.string.error_category
    FinanceRule.VALID_SUBCATEGORY -> R.string.error_subcategory
    FinanceRule.ACTIVE_SUBCATEGORY -> R.string.error_active_subcategory
    FinanceRule.MISSING_MOVEMENT -> R.string.error_missing_movement
    FinanceRule.CATEGORY_EXISTS -> R.string.error_category_exists
    FinanceRule.CATEGORY_TYPE -> R.string.error_category_type
    FinanceRule.KEEP_CATEGORY_PARENT -> R.string.error_category_keep
    FinanceRule.PARENT_CATEGORY -> R.string.error_category_parent
    FinanceRule.CATEGORY_IN_USE -> R.string.category_delete_used
    FinanceRule.CATEGORY_IN_TEMPLATE -> R.string.category_delete_template
    FinanceRule.CATEGORY_HAS_CHILDREN -> R.string.category_delete_children
    FinanceRule.CATEGORY_IN_BUDGET -> R.string.category_delete_budget
    FinanceRule.BUDGET_NAME_AND_LIMIT -> R.string.error_budget_name_limit
    FinanceRule.BUDGET_INTERVAL -> R.string.error_budget_interval
    FinanceRule.BUDGET_ACCOUNT_CURRENCY -> R.string.error_budget_currency
    FinanceRule.BUDGET_EXPENSE_CATEGORIES -> R.string.error_budget_categories
    FinanceRule.TEMPLATE_NAME -> R.string.error_template_name
    FinanceRule.MISSING_TEMPLATE -> R.string.error_missing_template
    FinanceRule.TODAY_OR_FUTURE -> R.string.error_today_or_future
    FinanceRule.FIRST_REPEAT_AFTER_MOVEMENT -> R.string.error_first_repeat
    FinanceRule.MISSING_RULE -> R.string.error_missing_rule
    FinanceRule.DATE_BEFORE_NEXT -> R.string.error_before_next
    FinanceRule.NEXT_DATE_CHANGED -> R.string.error_next_date
    FinanceRule.ALREADY_PROCESSED -> R.string.error_processed
    FinanceRule.BACKUP_FORMAT -> R.string.error_backup_format
    FinanceRule.BACKUP_VERSION -> R.string.error_backup_version
}

fun UiStrings.label(value: RepeatFrequency): String = invoke(when (value) {
    RepeatFrequency.BUSINESS_DAYS -> R.string.repeat_unit_business_days
    RepeatFrequency.DAILY -> R.string.repeat_daily
    RepeatFrequency.WEEKLY -> R.string.repeat_weekly
    RepeatFrequency.EVERY_TWO_WEEKS -> R.string.repeat_fortnightly
    RepeatFrequency.MONTHLY -> R.string.repeat_monthly
    RepeatFrequency.YEARLY -> R.string.repeat_yearly
})

fun UiStrings.label(value: MonthEnd): String = invoke(when (value) {
    MonthEnd.FIXED_DAY -> R.string.repeat_fixed_day
    MonthEnd.LAST_DAY -> R.string.repeat_last_day
    MonthEnd.LAST_WEEKDAY -> R.string.repeat_last_weekday
})

fun UiStrings.repeatInterval(frequency: RepeatFrequency, interval: Int): String {
    val (unit, count) = if (frequency == RepeatFrequency.EVERY_TWO_WEEKS) RepeatFrequency.WEEKLY to interval * 2
        else frequency to interval
    return quantity(when (unit) {
        RepeatFrequency.DAILY -> R.plurals.repeat_every_days
        RepeatFrequency.BUSINESS_DAYS -> R.plurals.repeat_every_business_days
        RepeatFrequency.WEEKLY, RepeatFrequency.EVERY_TWO_WEEKS -> R.plurals.repeat_every_weeks
        RepeatFrequency.MONTHLY -> R.plurals.repeat_every_months
        RepeatFrequency.YEARLY -> R.plurals.repeat_every_years
    }, count)
}


fun UiStrings.transferDestinationName(data: FinanceSnapshot, movement: Movement): String? =
    if (movement.isExternalTransfer) movement.externalRecipient?.takeIf(String::isNotBlank)
        ?: invoke(R.string.transfer_external_destination)
    else data.accountById[movement.destinationId]?.name
