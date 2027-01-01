package com.saldoclaro.domain

import com.saldoclaro.domain.model.*
import com.saldoclaro.domain.assistant.*
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ImageMovementTest {
    private val today = LocalDate.of(2026, 11, 29)
    private val food = Category("food", "Alimentación", MovementType.EXPENSE, CategoryIcon.FOOD)
    private val market = Category("market", "Mercado", MovementType.EXPENSE, CategoryIcon.SHOPPING, food.id)
    private val data = FinanceSnapshot(categories = listOf(food, market))
    private val fields = ImageMovementFields("D1", "Verduras", "38500", ImageAmountKind.TOTAL,
        "2026-11-28", CurrencyCode.COP, "Mercado")

    @Test fun invoiceBecomesAnEditableExpenseWithContext() {
        val result = requireNotNull(data.imageMovementDraft(fields, today))
        assertEquals("D1 · Verduras", result.movement.note)
        assertEquals(3_850_000L, result.movement.amountMinor)
        assertEquals(today.minusDays(1), result.detectedDate)
        assertEquals(CurrencyCode.COP, result.detectedCurrency)
        assertEquals(food.id, result.movement.category)
        assertEquals(market.id, result.movement.subcategory)
        assertEquals(0L, result.movement.id)
        assertEquals(0L, result.movement.accountId)
    }

    @Test fun aProductWithNoClearlyVisibleAmountStillProvidesContext() {
        val result = requireNotNull(data.imageMovementDraft(
            fields.copy(merchant = null, description = "Zapatillas", amount = "49990", amountKind = null,
                date = "2026-14-14", currency = null, category = null), today))
        assertEquals("Zapatillas", result.movement.note)
        assertEquals(0L, result.movement.amountMinor)
        assertNull(result.amountKind)
        assertNull(result.detectedDate)
        assertEquals(today.toEpochDay(), result.movement.day)
        assertNull(result.detectedCurrency)
    }

    @Test fun preservesTheDistinctionBetweenListedPriceAndFinalTotal() {
        val result = requireNotNull(data.imageMovementDraft(fields.copy(amountKind = ImageAmountKind.LISTED_PRICE), today))
        assertEquals(ImageAmountKind.LISTED_PRICE, result.amountKind)
        assertEquals(3_850_000L, result.movement.amountMinor)
    }

    @Test fun imageWithoutUsableContextDoesNotProduceADraft() {
        assertNull(data.imageMovementDraft(fields.copy(merchant = "", description = null, amount = "-20"), today))
    }
}
