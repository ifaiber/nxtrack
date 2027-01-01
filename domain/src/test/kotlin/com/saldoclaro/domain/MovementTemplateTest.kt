package com.saldoclaro.domain

import com.saldoclaro.domain.model.*
import com.saldoclaro.domain.rules.*
import org.junit.Assert.*
import org.junit.Test

class MovementTemplateTest {
    private val account = Account(1, "Crédito principal", AccountType.CREDIT, CurrencyCode.COP, 30_000)
    private val category = Category("home", "Hogar", MovementType.EXPENSE, CategoryIcon.HOME)
    private val child = Category("groceries", "Mercado", MovementType.EXPENSE, CategoryIcon.GROCERIES, "home")
    private val template = MovementTemplate(1, "Compra semanal",
        Movement(type = MovementType.EXPENSE, accountId = 1, amountMinor = 0, day = 0,
            category = category.id, subcategory = child.id, note = "Panadería"))
    private val data = FinanceSnapshot(accounts = listOf(account), categories = listOf(category, child),
        movementTemplates = listOf(template))

    @Test fun searchesNamesNotesAccountsAndCategoriesWithoutAccentSensitivity() {
        assertEquals(listOf(template), data.searchTemplates("semanal panaderia"))
        assertEquals(listOf(template), data.searchTemplates("credito mercado"))
        assertTrue(data.searchTemplates("transporte").isEmpty())
    }

    @Test fun archivedSelectionsLeaveTemplateStoredButPreventUse() {
        assertTrue(data.canUseTemplate(template))
        assertFalse(data.copy(accounts = listOf(account.copy(archived = true))).canUseTemplate(template))
        assertFalse(data.copy(categories = listOf(category, child.copy(archived = true))).canUseTemplate(template))
    }
}
