package com.saldoclaro.domain.usecase

import com.saldoclaro.domain.model.*
import com.saldoclaro.domain.repository.FinanceStore
import com.saldoclaro.domain.rules.hasValidTransferDestination
import com.saldoclaro.domain.rules.validatedTemplateAmount

internal class MovementValidator(private val store: FinanceStore) {
    suspend fun validateTemplate(template: Movement, variable: Boolean): Movement =
        template.validatedTemplateAmount(variable, ::validate)

    suspend fun validate(movement: Movement): Movement {
        requireRule(movement.amountMinor in 1..MAX_MINOR, FinanceRule.POSITIVE_AMOUNT)
        requireRule(movement.minuteOfDay == null || movement.minuteOfDay in 0 until 1440, FinanceRule.TIME)
        val previous = if (movement.id == 0L) null else store.movements.find(movement.id)
        val source = requireRuleNotNull(store.accounts.find(movement.accountId), FinanceRule.SELECT_ACCOUNT)
        requireRule(!source.archived || previous?.accountId == source.id, FinanceRule.ARCHIVED_ACCOUNT)
        return if (movement.type == MovementType.TRANSFER) {
            val destination = movement.destinationId?.let { store.accounts.find(it) }
            val transfer = movement.copy(category = null, subcategory = null, note = movement.note.trim(),
                externalRecipient = movement.externalRecipient?.trim()?.takeUnless(String::isBlank),
                installments = null)
            requireRule(transfer.hasValidTransferDestination(source, destination), FinanceRule.TRANSFER_DESTINATION)
            requireRule(destination == null || !destination.archived || previous?.destinationId == destination.id, FinanceRule.ARCHIVED_DESTINATION)
            transfer
        } else {
            val category = movement.category?.let { store.categories.find(it) }
            requireRule(category?.type == movement.type && category.parentId == null &&
                (!category.archived || previous?.category == category.id), FinanceRule.ACTIVE_CATEGORY)
            movement.subcategory?.let { id ->
                requireRule(id != category.id, FinanceRule.VALID_SUBCATEGORY)
                val path = store.categories.ancestors(id)
                requireRule(path.firstOrNull()?.id == id && path.lastOrNull()?.id == category.id &&
                    (previous?.subcategory == id || path.none(Category::archived)), FinanceRule.ACTIVE_SUBCATEGORY)
            }
            // Only card purchases are billed in installments; one installment is the same as none.
            val installments = movement.installments.takeIf {
                movement.type == MovementType.EXPENSE && source.type == AccountType.CREDIT
            }
            requireRule(installments == null || installments in 1..MAX_INSTALLMENTS, FinanceRule.INSTALLMENTS)
            movement.copy(destinationId = null, receivedMinor = null, externalRecipient = null, note = movement.note.trim(),
                installments = installments?.takeIf { it > 1 })
        }
    }
}
