package com.saldoclaro.core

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

    @Test fun backupKeepsUndefinedAmountAndDoesNotCreateAMovement() {
        val loaded = BackupCodec.decode(BackupCodec.encode(data))
        assertTrue(loaded.movementTemplates.single().amountUndefined)
        assertEquals(template, loaded.movementTemplates.single())
        assertTrue(loaded.movements.isEmpty())
        assertEquals(30_000L, loaded.balance(account))
    }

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

    @Test fun backupKeepsFixedAndUndefinedExternalTransfers() {
        val outgoing = MovementTemplate(2, "Proveedor",
            Movement(type = MovementType.TRANSFER, accountId = 1, amountMinor = 2_500, day = 0,
                externalRecipient = "Vecino"))
        val variable = outgoing.copy(id = 3, movement = outgoing.movement.copy(amountMinor = 0))
        val snapshot = data.copy(movementTemplates = listOf(outgoing, variable))
        assertEquals(snapshot.movementTemplates, BackupCodec.decode(BackupCodec.encode(snapshot)).movementTemplates)
    }
}
