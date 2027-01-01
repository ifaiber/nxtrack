package com.saldoclaro.data.local

import com.saldoclaro.domain.model.*
import org.junit.Assert.assertEquals
import org.junit.Test

/** Every field differs from its default, so a column dropped by a mapper breaks the round trip. */
class MappersTest {
    private val movement = Movement(id = 7, type = MovementType.TRANSFER, accountId = 2, amountMinor = 300,
        destinationId = 3, receivedMinor = 400, category = "cat", subcategory = "sub", minuteOfDay = 61,
        note = "nota", day = 20_000, occurrence = SeriesOccurrence(4, 19_999), externalRecipient = "tercero", installments = 6)

    @Test fun entitiesKeepEveryField() {
        val color = requireNotNull(HexIconColor.parse("#123456"))
        val category = Category("id", "nombre", MovementType.INCOME, CategoryIcon.CAR, "padre", true, color)
        assertEquals(category, category.toEntity().toDomain())
        val account = Account(1, "cuenta", AccountType.CREDIT, CurrencyCode.USD, -5, true, 10, "detalle",
            CategoryIcon.CARD, IconColor.AMBER, 500, 20_500, 15, 5)
        assertEquals(account, account.toEntity().toDomain())
        assertEquals(movement, movement.toEntity().toDomain())
        val budget = Budget(1, "presupuesto", CurrencyCode.USD, 9, setOf("1"), setOf("a"), 100, 3,
            BudgetUnit.WEEK, setOf("b"))
        assertEquals(budget, budget.toEntity().toDomain())
        val rule = RecurringRule(5, movement, 31, RecurrenceMode.MANUAL, true, RepeatFrequency.YEARLY, 2, true,
            true, MonthEnd.LAST_DAY, 21_000, 4, 22_000)
        assertEquals(rule, rule.toEntity().toDomain())
        val pending = PendingOccurrence(5, movement, 20_100, true)
        assertEquals(pending, pending.toEntity().toDomain())
        val reconciliation = AccountReconciliation(1, 2, 3, 4, 5)
        assertEquals(reconciliation, reconciliation.toEntity().toDomain())
        val template = MovementTemplate(6, "plantilla", movement)
        assertEquals(template, template.toEntity().toDomain())
    }
}
