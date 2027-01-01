package com.saldoclaro.domain.model

enum class MovementType(val label: String) { EXPENSE("Gasto"), INCOME("Ingreso"), TRANSFER("Transferencia") }

data class Movement(
    val id: Long = 0,
    val type: MovementType,
    val accountId: Long,
    val amountMinor: Long,
    val destinationId: Long? = null,
    val receivedMinor: Long? = null,
    val category: String? = null,
    val subcategory: String? = null,
    val minuteOfDay: Int? = null,
    val note: String = "",
    val day: Long,
    val occurrence: SeriesOccurrence? = null,
    val externalRecipient: String? = null,
    /** Number of card statements a credit purchase is billed in; null means one. */
    val installments: Int? = null,
) {
    val isExternalTransfer: Boolean get() = type == MovementType.TRANSFER && destinationId == null
}

const val MAX_EXTERNAL_RECIPIENT_LENGTH = 80
const val MAX_INSTALLMENTS = 48

internal inline fun Movement.forEachAccountDelta(add: (accountId: Long, delta: Long) -> Unit) {
    add(accountId, if (type == MovementType.INCOME) amountMinor else -amountMinor)
    if (destinationId != null && receivedMinor != null) add(destinationId, receivedMinor)
}

/** The scheduled date is stable even if the movement is posted on another date. */
data class SeriesOccurrence(val ruleId: Long, val scheduledDay: Long)

enum class SeriesScope { SINGLE, THIS_AND_FUTURE }
