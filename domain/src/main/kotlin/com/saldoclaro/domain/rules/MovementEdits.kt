package com.saldoclaro.domain.rules

import com.saldoclaro.domain.model.Movement

/** Keep scheduled dates and any independent overrides on fields the user left alone. */
internal class MovementEdits(private val previous: Movement, private val edited: Movement) {
    fun applyTo(target: Movement): Movement {
        val routingChanged = previous.type != edited.type || previous.accountId != edited.accountId ||
            previous.destinationId != edited.destinationId
        val amountChanged = previous.amountMinor != edited.amountMinor || previous.receivedMinor != edited.receivedMinor
        val categoryChanged = previous.category != edited.category || previous.subcategory != edited.subcategory

        return target.copy(
            type = if (routingChanged) edited.type else target.type,
            accountId = if (routingChanged) edited.accountId else target.accountId,
            destinationId = if (routingChanged) edited.destinationId else target.destinationId,
            externalRecipient = if (routingChanged || previous.externalRecipient != edited.externalRecipient) {
                edited.externalRecipient
            } else target.externalRecipient,
            amountMinor = if (routingChanged || amountChanged) edited.amountMinor else target.amountMinor,
            receivedMinor = if (routingChanged || amountChanged) edited.receivedMinor else target.receivedMinor,
            category = if (routingChanged || categoryChanged) edited.category else target.category,
            subcategory = if (routingChanged || categoryChanged) edited.subcategory else target.subcategory,
            minuteOfDay = if (previous.minuteOfDay != edited.minuteOfDay) edited.minuteOfDay else target.minuteOfDay,
            note = if (previous.note != edited.note) edited.note else target.note,
            installments = if (routingChanged || previous.installments != edited.installments) {
                edited.installments
            } else target.installments,
        )
    }
}
