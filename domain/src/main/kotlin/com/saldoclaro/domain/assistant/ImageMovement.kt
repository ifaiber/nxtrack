package com.saldoclaro.domain.assistant

import com.saldoclaro.domain.model.*
import com.saldoclaro.domain.rules.*

import java.time.LocalDate
import java.time.format.DateTimeParseException

interface ImageMovementProvider {
    suspend fun inspectExpenseImage(jpeg: ByteArray, language: String): ImageMovementFields?
}

enum class ImageAmountKind { TOTAL, LISTED_PRICE }

data class ImageMovementFields(
    val merchant: String?,
    val description: String?,
    val amount: String?,
    val amountKind: ImageAmountKind?,
    val date: String?,
    val currency: CurrencyCode?,
    val category: String?,
)

data class ImageMovementDraft(
    val movement: Movement,
    val amountKind: ImageAmountKind?,
    val detectedDate: LocalDate?,
    val detectedCurrency: CurrencyCode?,
)

/** A photo can suggest fields for an expense; the editable draft uses no account or persistent ID. */
fun FinanceSnapshot.imageMovementDraft(fields: ImageMovementFields, today: LocalDate): ImageMovementDraft? {
    val amount = fields.amountKind?.let { fields.amount?.let(::parseMinor) }?.takeIf { it > 0 }
    val date = try {
        fields.date?.let(LocalDate::parse)?.takeIf { it.year in 1..9999 }
    } catch (_: DateTimeParseException) {
        null
    }
    val note = listOfNotNull(fields.merchant, fields.description).map(String::trim)
        .filter(String::isNotEmpty).distinctBy(::movementSearchKey).joinToString(" · ").take(160)
    if (note.isEmpty() && amount == null) return null

    val path = assistantCategoryPath(fields.category, MovementType.EXPENSE)
    return ImageMovementDraft(
        Movement(type = MovementType.EXPENSE, accountId = 0, amountMinor = amount ?: 0,
            day = (date ?: today).toEpochDay(), category = path.firstOrNull()?.id,
            subcategory = path.lastOrNull()?.takeIf { path.size > 1 }?.id, note = note),
        fields.amountKind.takeIf { amount != null }, date, fields.currency,
    )
}
