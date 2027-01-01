package com.saldoclaro.domain.model

import kotlin.contracts.ExperimentalContracts
import kotlin.contracts.contract

/** Business rules a user can break. [message] keeps the original Spanish text. */
enum class FinanceRule(val message: String) {
    MISSING_ACCOUNT("La cuenta ya no está disponible."),
    NAME_LENGTH("Escribe un nombre de hasta 50 caracteres."),
    CREDIT_LIMIT("Revisa el límite de crédito."),
    SAVINGS_GOAL("Revisa la meta de ahorro y su fecha."),
    CARD_DATES("Define el día de corte y el de pago, o ninguno."),
    INSTALLMENTS("Elige entre 1 y 48 cuotas."),
    ACCOUNT_HAS_INSTALLMENTS("Esta tarjeta tiene compras a cuotas y se mantiene como crédito."),
    DETAILS_LENGTH("Escribe hasta 500 caracteres en detalles."),
    KEEP_CURRENCY("La moneda de una cuenta existente se conserva."),
    KEEP_LOAN_TYPE("Una cuenta existente no puede convertirse en préstamo ni dejar de serlo."),
    OPENING_BALANCE_RANGE("El ajuste excede el rango permitido para el saldo inicial."),
    CURRENT_BALANCE("Revisa el saldo actual."),
    RECONCILIATION_DATE("Revisa la fecha de conciliación."),
    RECONCILIATION_AMOUNT("Revisa el importe de conciliación."),
    CONFIRM_ADJUSTMENT("Confirma el ajuste de saldo."),
    ARCHIVED_ACCOUNT("La cuenta está archivada."),
    REPEAT_NEW_MOVEMENT("Crea un movimiento nuevo para programar la repetición."),
    POSITIVE_AMOUNT("Introduce un importe mayor que cero."),
    TIME("Revisa la hora."),
    SELECT_ACCOUNT("Selecciona una cuenta."),
    TRANSFER_DESTINATION("Revisa el destino y el importe de la transferencia."),
    ARCHIVED_DESTINATION("El destino está archivado."),
    ACTIVE_CATEGORY("Selecciona una categoría activa."),
    VALID_SUBCATEGORY("Selecciona una subcategoría válida."),
    ACTIVE_SUBCATEGORY("Selecciona una subcategoría activa."),
    MISSING_MOVEMENT("Este movimiento ya no existe."),
    CATEGORY_EXISTS("Ya existe una categoría con este nombre."),
    CATEGORY_TYPE("Elige ingreso o gasto."),
    KEEP_CATEGORY_PARENT("El tipo y la categoría superior se conservan."),
    PARENT_CATEGORY("Selecciona una categoría superior válida."),
    CATEGORY_IN_USE("Esta categoría tiene movimientos o recurrencias vinculados. Puedes archivarla."),
    CATEGORY_IN_TEMPLATE("Esta categoría está vinculada a una plantilla. Puedes archivarla."),
    CATEGORY_HAS_CHILDREN("Esta categoría tiene subcategorías. Puedes archivarla."),
    CATEGORY_IN_BUDGET("Esta categoría está vinculada a un presupuesto. Puedes archivarla."),
    BUDGET_NAME_AND_LIMIT("Escribe un nombre y un límite mayor que cero."),
    BUDGET_INTERVAL("Revisa el intervalo y la fecha de inicio."),
    BUDGET_ACCOUNT_CURRENCY("Las cuentas deben estar en la moneda del presupuesto."),
    BUDGET_EXPENSE_CATEGORIES("Selecciona categorías de gasto."),
    TEMPLATE_NAME("Escribe un nombre para la plantilla."),
    MISSING_TEMPLATE("La plantilla ya no está disponible."),
    TODAY_OR_FUTURE("Selecciona hoy o una fecha futura."),
    FIRST_REPEAT_AFTER_MOVEMENT("La primera repetición debe ser posterior al movimiento."),
    MISSING_RULE("Este movimiento recurrente ya no existe."),
    DATE_BEFORE_NEXT("La fecha no puede ser anterior a la próxima ocurrencia."),
    NEXT_DATE_CHANGED("La próxima fecha cambió. Revisa el calendario."),
    ALREADY_PROCESSED("Esta ocurrencia ya se procesó."),
    BACKUP_FORMAT("Selecciona un respaldo JSON de Saldo Claro."),
    BACKUP_VERSION("La versión de este respaldo no es compatible."),
}

/** Extends [IllegalArgumentException] so that existing handlers keep working. */
class FinanceRuleException(val rule: FinanceRule) : IllegalArgumentException(rule.message)

@OptIn(ExperimentalContracts::class)
fun requireRule(condition: Boolean, rule: FinanceRule) {
    contract { returns() implies condition }
    if (!condition) throw FinanceRuleException(rule)
}

@OptIn(ExperimentalContracts::class)
fun <T : Any> requireRuleNotNull(value: T?, rule: FinanceRule): T {
    contract { returns() implies (value != null) }
    return value ?: throw FinanceRuleException(rule)
}
