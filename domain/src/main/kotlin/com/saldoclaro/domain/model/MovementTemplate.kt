package com.saldoclaro.domain.model

const val MAX_TEMPLATE_NAME_LENGTH = 60

data class MovementTemplate(
    val id: Long = 0,
    val name: String,
    val movement: Movement,
) {
    val amountUndefined: Boolean get() = movement.amountMinor == 0L
}
