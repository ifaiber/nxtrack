package com.saldoclaro.domain.rules

import com.saldoclaro.domain.model.*

fun FinanceSnapshot.searchTemplates(query: String): List<MovementTemplate> {
    val terms = movementSearchKey(query).split(' ').filter(String::isNotBlank)
    return movementTemplates.filter { template ->
        val movement = template.movement
        val searchable = listOfNotNull(
            template.name, movement.note, movement.externalRecipient, movement.type.label,
            accountById[movement.accountId]?.name, accountById[movement.destinationId]?.name,
            categoryById[movement.category]?.name,
        ) + categoryPath(movement.subcategory).map(Category::name)
        val key = movementSearchKey(searchable.joinToString(" "))
        terms.all { it in key }
    }
}

fun FinanceSnapshot.canUseTemplate(template: MovementTemplate): Boolean {
    val movement = template.movement
    if (accountById[movement.accountId]?.archived != false) return false
    if (movement.type == MovementType.TRANSFER) {
        return movement.isExternalTransfer || accountById[movement.destinationId]?.archived == false
    }
    if (categoryById[movement.category]?.archived != false) return false
    val subcategory = movement.subcategory ?: return true
    val path = categoryPath(subcategory)
    return path.lastOrNull()?.id == subcategory && path.none(Category::archived)
}

internal suspend fun Movement.validatedTemplateAmount(
    variable: Boolean, validate: suspend (Movement) -> Movement,
): Movement {
    if (!variable) return validate(this)
    val sampleReceived = 1L.takeIf { type == MovementType.TRANSFER && !isExternalTransfer }
    return validate(copy(amountMinor = 1, receivedMinor = sampleReceived))
        .copy(amountMinor = 0, receivedMinor = null)
}
