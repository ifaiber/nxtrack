package com.saldoclaro.domain.usecase

import com.saldoclaro.domain.model.*
import com.saldoclaro.domain.repository.FinanceStore
import com.saldoclaro.domain.rules.MovementEdits

class MovementUseCases internal constructor(
    private val store: FinanceStore,
    private val validator: MovementValidator,
    private val recurrences: RecurrenceUseCases,
) {
    suspend fun save(movement: Movement, repeat: RepeatSettings? = null): Unit = store.transactions.inTransaction {
        requireRule(repeat == null || movement.id == 0L, FinanceRule.REPEAT_NEW_MOVEMENT)
        if (movement.id != 0L) {
            edit(movement, SeriesScope.SINGLE)
        } else {
            val entry = movement.copy(occurrence = null)
            if (repeat?.variableAmount == true) {
                recurrences.create(entry, repeat)
            } else {
                val validated = validator.validate(entry)
                val occurrence = repeat?.let { recurrences.create(validated, it) }
                store.movements.insert(validated.copy(occurrence = occurrence))
            }
        }
    }

    suspend fun edit(movement: Movement, scope: SeriesScope) = store.transactions.inTransaction {
        val previous = requireRuleNotNull(store.movements.find(movement.id), FinanceRule.MISSING_MOVEMENT)
        val updated = validator.validate(movement.copy(occurrence = previous.occurrence))
        val occurrence = previous.occurrence
        if (scope == SeriesScope.THIS_AND_FUTURE && occurrence != null) {
            recurrences.editFrom(occurrence, MovementEdits(previous, updated))
        }
        store.movements.save(updated)
    }

    /**
     * Puts back a movement removed with [SeriesScope.SINGLE], keeping its id and series occurrence. It skips the
     * rules for new entries, which would drop the occurrence or reject accounts and categories archived since.
     */
    suspend fun restoreDeleted(movement: Movement) = store.transactions.inTransaction {
        if (store.movements.find(movement.id) != null) return@inTransaction
        val source = requireRuleNotNull(store.accounts.find(movement.accountId), FinanceRule.MISSING_ACCOUNT)
        movement.destinationId?.let { requireRuleNotNull(store.accounts.find(it), FinanceRule.MISSING_ACCOUNT) }
        listOfNotNull(movement.category, movement.subcategory).forEach {
            requireRuleNotNull(store.categories.find(it), FinanceRule.ACTIVE_CATEGORY)
        }
        // Deleted rules are kept, so a missing one means the data was replaced in the meantime.
        movement.occurrence?.let { requireRuleNotNull(store.recurrences.findRule(it.ruleId), FinanceRule.MISSING_RULE) }
        // The card may have stopped being one after the deletion, when nothing used its installments anymore.
        store.movements.insert(movement.copy(installments = movement.installments.takeIf { source.type == AccountType.CREDIT }))
    }

    suspend fun delete(movement: Movement, scope: SeriesScope = SeriesScope.SINGLE) = store.transactions.inTransaction {
        val saved = store.movements.find(movement.id) ?: return@inTransaction
        val occurrence = saved.occurrence
        if (scope == SeriesScope.THIS_AND_FUTURE && occurrence != null) {
            recurrences.stopFrom(occurrence)
        } else {
            store.movements.delete(saved)
        }
    }
}
