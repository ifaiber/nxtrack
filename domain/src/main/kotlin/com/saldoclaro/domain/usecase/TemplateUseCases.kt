package com.saldoclaro.domain.usecase

import com.saldoclaro.domain.model.*
import com.saldoclaro.domain.repository.FinanceStore

class TemplateUseCases internal constructor(
    private val store: FinanceStore,
    private val validator: MovementValidator,
) {
    suspend fun save(template: MovementTemplate): Unit = store.transactions.inTransaction {
        val name = template.name.trim()
        requireRule(name.isNotEmpty() && name.length <= MAX_TEMPLATE_NAME_LENGTH, FinanceRule.TEMPLATE_NAME)
        requireRule(template.id == 0L || store.templates.exists(template.id), FinanceRule.MISSING_TEMPLATE)
        val movement = validator.validateTemplate(
            template.movement.copy(id = 0, day = 0, minuteOfDay = null, occurrence = null), template.amountUndefined)
        store.templates.save(template.copy(name = name, movement = movement))
    }

    suspend fun delete(id: Long) = store.templates.delete(id)
}
