package com.saldoclaro.ui

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import java.util.Locale
import com.saldoclaro.core.*

enum class AppLanguage(val tag: String, val displayName: String) {
    SPANISH("es-CO", "Español"),
    ENGLISH("en-US", "English"),
}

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

fun UiStrings.errorMessage(message: String?, fallback: String): String {
    val resource = when (message) {
        "La cuenta ya no está disponible." -> R.string.error_missing_account
        "Escribe un nombre de hasta 50 caracteres." -> R.string.error_name
        "Revisa el límite de crédito." -> R.string.error_credit
        "Escribe hasta 500 caracteres en detalles." -> R.string.error_details
        "La moneda de una cuenta existente se conserva." -> R.string.error_currency
        "El ajuste excede el rango permitido para el saldo inicial." -> R.string.error_opening_balance
        "Revisa el saldo actual." -> R.string.error_balance
        "Crea un movimiento nuevo para programar la repetición." -> R.string.error_repeat_new
        "Introduce un importe mayor que cero." -> R.string.error_positive
        "Revisa la hora." -> R.string.error_time
        "Selecciona una cuenta." -> R.string.error_select_account
        "La cuenta está archivada." -> R.string.error_archived_account
        "El destino está archivado." -> R.string.error_archived_destination
        "El origen y el destino deben ser distintos." -> R.string.error_same_account
        "Introduce el importe recibido." -> R.string.error_received
        "En la misma moneda, ambos importes deben ser iguales." -> R.string.error_same_currency_amount
        "Selecciona una cuenta de destino." -> R.string.error_destination
        "Selecciona una categoría activa." -> R.string.error_category
        "Selecciona una subcategoría válida." -> R.string.error_subcategory
        "Selecciona una subcategoría activa." -> R.string.error_active_subcategory
        "Esta categoría tiene movimientos o recurrencias vinculados. Puedes archivarla." -> R.string.category_delete_used
        "Esta categoría tiene subcategorías. Puedes archivarla." -> R.string.category_delete_children
        "Esta categoría está vinculada a un presupuesto. Puedes archivarla." -> R.string.category_delete_budget
        "Elige ingreso o gasto." -> R.string.error_category_type
        "Este movimiento recurrente ya no existe." -> R.string.error_missing_rule
        "La próxima fecha cambió. Revisa el calendario." -> R.string.error_next_date
        "Esta ocurrencia ya se procesó." -> R.string.error_processed
        "Las cuentas deben estar en la moneda del presupuesto." -> R.string.error_budget_currency
        "Selecciona un respaldo JSON de Saldo Claro." -> R.string.error_backup_format
        "La versión de este respaldo no es compatible." -> R.string.error_backup_version
        else -> null
    }
    if (resource != null) return invoke(resource)
    return if (locale.language == "es") message ?: fallback else fallback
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
