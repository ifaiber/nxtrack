package com.saldoclaro.domain.rules

import com.saldoclaro.domain.model.*
import java.time.LocalDate

fun FinanceSnapshot.validateBackup() {
    fun validateIds(ids: List<Long>) {
        require(ids.all { it in 1 until Long.MAX_VALUE } && ids.toSet().size == ids.size) {
            "El respaldo contiene identificadores inválidos o duplicados."
        }
    }
    validateIds(accounts.map(Account::id))
    validateIds(movements.map(Movement::id))
    validateIds(budgets.map(Budget::id))
    require(categoryById.size == categories.size && categories.all {
        it.id.isNotBlank() && ',' !in it.id && it.name.isNotBlank() && it.type != MovementType.TRANSFER
    }) { "El respaldo contiene categorías inválidas o duplicadas." }
    val roots = mutableMapOf<String, String>()
    categories.forEach { category ->
        val path = mutableSetOf<String>()
        var current = category
        while (current.id !in roots && current.parentId != null) {
            require(path.add(current.id)) { "El respaldo contiene un ciclo entre categorías." }
            current = requireNotNull(current.parentId?.let(categoryById::get)?.takeIf { it.type == category.type }) {
                "Hay una categoría superior inválida en el respaldo."
            }
        }
        val root = roots[current.id] ?: current.id
        path.forEach { roots[it] = root }
        roots[category.id] = root
    }

    require(accounts.all { it.name.isNotBlank() && it.openingMinor in -MAX_MINOR..MAX_MINOR &&
            it.creditLimitMinor in 0..MAX_MINOR && it.details.length <= 500 &&
            (it.type == AccountType.CREDIT || it.creditLimitMinor == 0L) }) {
        "El respaldo contiene cuentas inválidas."
    }
    require(accounts.all { it.goalMinor in 0..MAX_MINOR &&
            (it.goalMinor == 0L || it.type != AccountType.CREDIT && !it.isLoan) &&
            it.goalDay.let { day -> day == null || it.goalMinor > 0L && day in goalDays } }) {
        "El respaldo contiene metas de ahorro inválidas."
    }
    require(accounts.all { account ->
        val days = listOfNotNull(account.statementDay, account.paymentDay)
        days.isEmpty() || account.type == AccountType.CREDIT && days.size == 2 && days.all { it in cardDays }
    }) { "El respaldo contiene fechas de tarjeta inválidas." }
    validateIds(reconciliations.map(AccountReconciliation::id))
    require(reconciliations.all {
        it.accountId in accountById && it.day in firstReconciliationDay..LocalDate.of(9999, 12, 31).toEpochDay() &&
            reconciliationDifference(it.recordedMinor, it.statementMinor) != null
    }) { "El respaldo contiene conciliaciones inválidas." }
    val recurringRules = recurrence.rules.associateBy(RecurringRule::id)
    validateIds(recurrence.rules.map(RecurringRule::id))
    require(recurrence.rules.all { it.anchorDay in 1..31 && it.template.id == 0L && it.template.occurrence == null && (it.remaining == null || it.remaining >= 0) &&
        (!it.deleted || it.remaining == 0) && it.interval in 1..MAX_REPEAT_INTERVAL &&
        (it.endDay == null || it.remaining == null || it.remaining == 0) &&
        (it.frequency != RepeatFrequency.BUSINESS_DAYS || LocalDate.ofEpochDay(it.template.day).dayOfWeek.value <= 5) && (it.resumeDay == null || it.paused && !it.deleted && it.remaining != 0) &&
        (!it.variableAmount || it.mode == RecurrenceMode.MANUAL) &&
        (it.monthEnd == MonthEnd.FIXED_DAY || it.frequency == RepeatFrequency.MONTHLY &&
            it.settings.firstOccurrence(it.template.day, it.anchorDay) == it.template.day) }) {
        "El respaldo tiene reglas de repetición inválidas."
    }
    val occurrences = mutableSetOf<Pair<Long, Long>>()
    require(recurrence.pending.all {
        val rule = recurringRules[it.ruleId]
        rule != null && !rule.deleted && it.template.id == 0L && it.template.occurrence == null && it.template.day < rule.template.day && (it.reminderDay == null || it.reminderDay >= it.template.day) &&
            occurrences.add(it.ruleId to it.template.day)
    }) { "El respaldo tiene ocurrencias pendientes inválidas o duplicadas." }

    require(movements.all { movement ->
        val occurrence = movement.occurrence
        occurrence == null || recurringRules[occurrence.ruleId]?.let { rule ->
            occurrence.scheduledDay < rule.template.day &&
                occurrences.add(occurrence.ruleId to occurrence.scheduledDay)
        } == true
    }) { "El respaldo tiene ocurrencias vinculadas inválidas o duplicadas." }

    validateIds(movementTemplates.map(MovementTemplate::id))
    require(movementTemplates.all {
        it.name.isNotBlank() && it.name.length <= MAX_TEMPLATE_NAME_LENGTH &&
            it.movement.id == 0L && it.movement.day == 0L && it.movement.minuteOfDay == null && it.movement.occurrence == null
    }) { "El respaldo contiene plantillas inválidas." }
    val templates = movementTemplates.asSequence().map { it.movement to it.amountUndefined } +
        recurrence.rules.asSequence().map { it.template to it.variableAmount } +
        recurrence.pending.asSequence().map { it.template to it.variableAmount }
    (movements.asSequence().map { it to false } + templates).forEach { (movement, variable) ->
        val source = requireNotNull(accountById[movement.accountId]) { "Hay un movimiento sin cuenta en el respaldo." }
        val validAmount = if (variable) movement.amountMinor == 0L
            else movement.amountMinor in 1..MAX_MINOR
        require(validAmount && (movement.minuteOfDay == null || movement.minuteOfDay in 0..1439)) {
            "Hay un movimiento con importe u hora inválidos."
        }
        require(movement.installments.let { count ->
            count == null || count in 2..MAX_INSTALLMENTS && movement.type == MovementType.EXPENSE &&
                source.type == AccountType.CREDIT
        }) { "Hay una compra a cuotas inválida en el respaldo." }
        if (movement.type == MovementType.TRANSFER) {
            val destination = accountById[movement.destinationId]
            require(movement.hasValidTransferDestination(source, destination, variable) &&
                movement.category == null && movement.subcategory == null) { "Hay una transferencia inválida en el respaldo." }
        } else {
            val category = categoryById[movement.category]
            require(category != null && category.type == movement.type && category.parentId == null &&
                movement.destinationId == null && movement.receivedMinor == null && movement.externalRecipient == null &&
                (movement.subcategory == null || movement.subcategory != category.id && roots[movement.subcategory] == category.id)) {
                "Hay un movimiento con una categoría o cuenta de destino inválida."
            }
        }
    }

    budgets.forEach { budget ->
        require(budget.name.isNotBlank() && budget.limitMinor in 1..MAX_MINOR &&
            budget.interval in 1..24 && (budget.startDay != null || budget.unit == BudgetUnit.MONTH && budget.interval == 1) &&
            budget.accountIds.all { id -> accountById[id.toLongOrNull()]?.currency == budget.currency && id.toLongOrNull()?.toString() == id } &&
            budget.selectedCategoryIds.all { categoryById[it]?.type == MovementType.EXPENSE }) { "Hay un presupuesto inválido en el respaldo." }
    }
}
