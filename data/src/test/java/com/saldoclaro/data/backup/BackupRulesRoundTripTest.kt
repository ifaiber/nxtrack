package com.saldoclaro.data.backup

import com.saldoclaro.domain.model.*
import com.saldoclaro.domain.rules.*
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/** Domain rules whose assertions also depend on the JSON backup format. */
class BackupRulesRoundTripTest {
    private val codec = JsonBackupCodec()

    @Test fun accountAndCategoryAppearanceRoundTripThroughBackups() {
        val account = Account(1, "Tarjeta", AccountType.CREDIT, CurrencyCode.USD, -25_000,
            creditLimitMinor = 100_000, details = "Pago el 15 de cada mes",
            icon = CategoryIcon.SHOPPING, iconColor = IconColor.BLUE)
        val category = Category("COFFEE", "Café", MovementType.EXPENSE,
            CategoryIcon.FOOD, iconColor = IconColor.AMBER)
        val snapshot = FinanceSnapshot(accounts = listOf(account), categories = listOf(category))
        assertEquals(snapshot, codec.decode(codec.encode(snapshot)))
    }

    @Test fun backupCanRoundTripReconciliationsAndChecksAccountReferences() {
        val date = LocalDate.of(2026, 11, 20)
        val day = date.toEpochDay()
        val account = Account(1L, "Principal", AccountType.BANK, CurrencyCode.COP, 100_000L)
        val adjustment = AccountReconciliation(1L, account.id, day, 100_000L, 95_000L)
        val data = FinanceSnapshot(accounts = listOf(account), reconciliations = listOf(adjustment))
        assertEquals(data, codec.decode(codec.encode(data)))
        assertThrows(IllegalArgumentException::class.java) {
            codec.decode(codec.encode(data.copy(accounts = emptyList())))
        }
    }

    @Test fun backupKeepsUndefinedAmountAndDoesNotCreateAMovement() {
        val account = Account(1, "Crédito principal", AccountType.CREDIT, CurrencyCode.COP, 30_000)
        val category = Category("home", "Hogar", MovementType.EXPENSE, CategoryIcon.HOME)
        val child = Category("groceries", "Mercado", MovementType.EXPENSE, CategoryIcon.GROCERIES, "home")
        val template = MovementTemplate(1, "Compra semanal",
            Movement(type = MovementType.EXPENSE, accountId = 1, amountMinor = 0, day = 0,
                category = category.id, subcategory = child.id, note = "Panadería"))
        val data = FinanceSnapshot(accounts = listOf(account), categories = listOf(category, child),
            movementTemplates = listOf(template))
        val loaded = codec.decode(codec.encode(data))
        assertTrue(loaded.movementTemplates.single().amountUndefined)
        assertEquals(template, loaded.movementTemplates.single())
        assertTrue(loaded.movements.isEmpty())
        assertEquals(30_000L, loaded.balance(account))
    }

    @Test fun backupKeepsFixedAndUndefinedExternalTransfers() {
        val account = Account(1, "Crédito principal", AccountType.CREDIT, CurrencyCode.COP, 30_000)
        val category = Category("home", "Hogar", MovementType.EXPENSE, CategoryIcon.HOME)
        val child = Category("groceries", "Mercado", MovementType.EXPENSE, CategoryIcon.GROCERIES, "home")
        val template = MovementTemplate(1, "Compra semanal",
            Movement(type = MovementType.EXPENSE, accountId = 1, amountMinor = 0, day = 0,
                category = category.id, subcategory = child.id, note = "Panadería"))
        val data = FinanceSnapshot(accounts = listOf(account), categories = listOf(category, child),
            movementTemplates = listOf(template))
        val outgoing = MovementTemplate(2, "Proveedor",
            Movement(type = MovementType.TRANSFER, accountId = 1, amountMinor = 2_500, day = 0,
                externalRecipient = "Vecino"))
        val variable = outgoing.copy(id = 3, movement = outgoing.movement.copy(amountMinor = 0))
        val snapshot = data.copy(movementTemplates = listOf(outgoing, variable))
        assertEquals(snapshot.movementTemplates, codec.decode(codec.encode(snapshot)).movementTemplates)
    }

    @Test fun backupKeepsVariablePendingAndDatedPauseWithoutAllowingZeroPostedMovements() {
        val account = Account(1, "Cuenta", AccountType.BANK, CurrencyCode.COP, 10_000)
        val category = Category("FOOD", "Alimentos", MovementType.EXPENSE, CategoryIcon.FOOD)
        val template = Movement(type = MovementType.EXPENSE, accountId = 1, category = "FOOD",
            amountMinor = 0, day = day(2026, 10, 30))
        val rule = RecurringRule(1, template, 31, RecurrenceMode.MANUAL, paused = true,
            remaining = 2, variableAmount = true, monthEnd = MonthEnd.LAST_WEEKDAY, resumeDay = day(2026, 11, 1))
        val pending = PendingOccurrence(1, template.copy(day = day(2026, 9, 30)), variableAmount = true)
        val data = FinanceSnapshot(accounts = listOf(account), categories = listOf(category),
            recurrence = RecurringState(listOf(rule), listOf(pending)))
        val restored = codec.decode(codec.encode(data))
        assertEquals(data, restored)
        assertEquals(10_000L, restored.balance(account))
        assertThrows(IllegalArgumentException::class.java) {
            codec.decode(codec.encode(data.copy(movements = listOf(template.copy(id = 1)))))
        }
    }

    @Test fun variableTransfersRoundTripAndMarkBothAccountsUntilAmountsAreConfirmed() {
        val source = Account(1, "Origen", AccountType.BANK, CurrencyCode.COP, 10_000)
        val destination = Account(2, "Destino", AccountType.BANK, CurrencyCode.USD, 1_000)
        val due = day(2026, 11, 10)
        val pending = Movement(type = MovementType.TRANSFER, accountId = source.id, destinationId = destination.id,
            amountMinor = 0, day = due)
        val rule = RecurringRule(1, pending.copy(day = day(2026, 12, 10)), 10, RecurrenceMode.MANUAL, variableAmount = true)
        val state = RecurringState(listOf(rule), listOf(PendingOccurrence(1, pending, variableAmount = true)))
        val data = FinanceSnapshot(accounts = listOf(source, destination), recurrence = state)
        val restored = codec.decode(codec.encode(data))
        assertEquals(data, restored)
        val projection = restored.liquidityProjection(state, MonthCycle(), LocalDate.ofEpochDay(due))
        assertTrue(projection.byAccount.getValue(source.id).hasUnknownAmounts)
        assertTrue(projection.byAccount.getValue(destination.id).hasUnknownAmounts)
        assertEquals(source.openingMinor, projection.byAccount.getValue(source.id).closingMinor)
        assertEquals(destination.openingMinor, projection.byAccount.getValue(destination.id).closingMinor)
        assertThrows(IllegalArgumentException::class.java) {
            codec.decode(codec.encode(data.copy(movements = listOf(pending.copy(id = 1)))))
        }
    }

    @Test fun schedulesAndPendingAmountsArePreservedByBackups() {
        val account = Account(1, "Cuenta", AccountType.BANK, CurrencyCode.COP, 10_000)
        val category = Category("FOOD", "Alimentos", MovementType.EXPENSE, CategoryIcon.FOOD)
        val template = Movement(type = MovementType.EXPENSE, accountId = account.id,
            amountMinor = 2_000, category = category.id, day = day(2026, 3, 31))
        val pending = PendingOccurrence(1, template.copy(day = day(2026, 2, 28), amountMinor = 1_000),
            reminderDay = day(2026, 3, 3))
        val rule = RecurringRule(1, template, 31, RecurrenceMode.MANUAL,
            frequency = RepeatFrequency.EVERY_TWO_WEEKS, remaining = 0)
        val data = FinanceSnapshot(accounts = listOf(account), categories = listOf(category),
            recurrence = RecurringState(listOf(rule), listOf(pending)))
        val restored = codec.decode(codec.encode(data))
        assertEquals(data, restored)
        assertEquals(10_000L, restored.balance(account))
        val oldJson = codec.encode(data).replace("\"version\": 4", "\"version\": 1").lineSequence().filterNot {
            listOf("frequency", "remaining", "reminderDay").any { field -> it.trimStart().startsWith("\"$field\":") }
        }.joinToString("\n")
        val old = codec.decode(oldJson)
        assertEquals(RepeatFrequency.MONTHLY, old.recurrence.rules.single().frequency)
        assertEquals(null, old.recurrence.rules.single().remaining)
        assertEquals(null, old.recurrence.pending.single().reminderDay)
        val invalid = data.copy(recurrence = RecurringState(listOf(rule), listOf(pending, pending)))
        assertThrows(IllegalArgumentException::class.java) { codec.decode(codec.encode(invalid)) }
    }

    @Test fun endDateIsPreservedInBackups() {
        val account = Account(1, "Cuenta", AccountType.BANK, CurrencyCode.COP, 100_000)
        val category = Category("FOOD", "Alimentos", MovementType.EXPENSE, CategoryIcon.FOOD)
        val start = day(2028, 2, 4)
        val end = day(2028, 2, 8)
        val movement = Movement(type = MovementType.EXPENSE, accountId = account.id, amountMinor = 2000,
            category = category.id, day = start)
        val rule = RecurringRule(1, movement, 4, RecurrenceMode.MANUAL, frequency = RepeatFrequency.BUSINESS_DAYS,
            interval = 2, endDay = end)
        val state = RecurringState(listOf(rule))
        val data = FinanceSnapshot(accounts = listOf(account), categories = listOf(category), recurrence = state)
        assertEquals(data, codec.decode(codec.encode(data)))
    }

    @Test fun externalTransferDebitsOnlyTheSourceAndSurvivesBackup() {
        val account = Account(1L, "Cuenta", AccountType.BANK, CurrencyCode.COP, 100_000)
        val day = LocalDate.of(2026, 12, 5).toEpochDay()
        val transfer = Movement(
            id = 1L, type = MovementType.TRANSFER, accountId = account.id, amountMinor = 25_000,
            day = day, minuteOfDay = 14 * 60 + 10, externalRecipient = "Proveedor",
        )
        val other = account.copy(id = 2L, name = "Ahorros")
        val snapshot = FinanceSnapshot(accounts = listOf(account, other), movements = listOf(transfer))
        val restored = codec.decode(codec.encode(snapshot))
        assertEquals(transfer, restored.movements.single())
        assertEquals(75_000L, restored.balance(account))
        assertEquals(100_000L, restored.balance(other))
    }

    @Test fun backupKeepsSeriesIdentityAfterChangingActualMovementDate() {
        val first = LocalDate.of(2026, 2, 28).toEpochDay()
        val next = LocalDate.of(2026, 3, 31).toEpochDay()
        val original = Movement(id = 1, type = MovementType.EXPENSE, accountId = 1, amountMinor = 1_000,
            category = "RENT", day = first, occurrence = SeriesOccurrence(4, first))
        fun snapshotWith(movement: Movement): FinanceSnapshot = FinanceSnapshot(
            accounts = listOf(Account(1, "Principal", AccountType.BANK, CurrencyCode.COP, 0)),
            categories = listOf(Category("RENT", "Arriendo", MovementType.EXPENSE, CategoryIcon.HOME)),
            movements = listOf(movement),
            recurrence = RecurringState(rules = listOf(RecurringRule(
                id = 4, template = original.copy(id = 0, day = next, occurrence = null),
                anchorDay = 31, mode = RecurrenceMode.MANUAL
            )))
        )
        val snapshot = snapshotWith(original.copy(day = next + 2))
        assertEquals(snapshot, codec.decode(codec.encode(snapshot)))
    }

    @Test fun backupRejectsDuplicateOccurrencesAndMissingRules() {
        val first = LocalDate.of(2026, 2, 28).toEpochDay()
        val next = LocalDate.of(2026, 3, 31).toEpochDay()
        val original = Movement(id = 1, type = MovementType.EXPENSE, accountId = 1, amountMinor = 1_000,
            category = "RENT", day = first, occurrence = SeriesOccurrence(4, first))
        fun snapshotWith(movement: Movement): FinanceSnapshot = FinanceSnapshot(
            accounts = listOf(Account(1, "Principal", AccountType.BANK, CurrencyCode.COP, 0)),
            categories = listOf(Category("RENT", "Arriendo", MovementType.EXPENSE, CategoryIcon.HOME)),
            movements = listOf(movement),
            recurrence = RecurringState(rules = listOf(RecurringRule(
                id = 4, template = original.copy(id = 0, day = next, occurrence = null),
                anchorDay = 31, mode = RecurrenceMode.MANUAL
            )))
        )
        val snapshot = snapshotWith(original)
        val duplicate = snapshot.copy(movements = listOf(original, original.copy(id = 2)))
        assertThrows(IllegalArgumentException::class.java) { codec.decode(codec.encode(duplicate)) }
        val missingRule = snapshot.copy(recurrence = RecurringState())
        assertThrows(IllegalArgumentException::class.java) { codec.decode(codec.encode(missingRule)) }
    }

    @Test fun removedRuleKeepsHistoricalSeriesLinksInBackups() {
        val first = LocalDate.of(2026, 2, 28).toEpochDay()
        val next = LocalDate.of(2026, 3, 31).toEpochDay()
        val original = Movement(id = 1, type = MovementType.EXPENSE, accountId = 1, amountMinor = 1_000,
            category = "RENT", day = first, occurrence = SeriesOccurrence(4, first))
        fun snapshotWith(movement: Movement): FinanceSnapshot = FinanceSnapshot(
            accounts = listOf(Account(1, "Principal", AccountType.BANK, CurrencyCode.COP, 0)),
            categories = listOf(Category("RENT", "Arriendo", MovementType.EXPENSE, CategoryIcon.HOME)),
            movements = listOf(movement),
            recurrence = RecurringState(rules = listOf(RecurringRule(
                id = 4, template = original.copy(id = 0, day = next, occurrence = null),
                anchorDay = 31, mode = RecurrenceMode.MANUAL
            )))
        )
        val snapshot = snapshotWith(original)
        val deletedRule = snapshot.recurrence.rules.single().copy(deleted = true, remaining = 0)
        val saved = snapshot.copy(recurrence = RecurringState(rules = listOf(deletedRule)))
        assertEquals(saved, codec.decode(codec.encode(saved)))
    }

    @Test fun directCategoryBudgetsSurviveBackups() {
        val monthEnd = LocalDate.of(2024, 1, 31)
        val root = Category("root", "Casa", MovementType.EXPENSE, CategoryIcon.HOME)
        val middle = Category("middle", "Servicios", root.type, root.icon, root.id)
        val leaf = Category("leaf", "Luz", root.type, root.icon, middle.id)
        val bank = Account(1, "Banco", AccountType.BANK, CurrencyCode.COP, 0)
        val rootExpense = Movement(id = 1, type = root.type, accountId = bank.id, amountMinor = 1500,
            category = root.id, day = monthEnd.toEpochDay())
        val middleExpense = rootExpense.copy(id = 2, subcategory = middle.id)
        val leafExpense = rootExpense.copy(id = 3, subcategory = leaf.id)
        val budget = Budget(id = 1, name = "Casa", currency = CurrencyCode.COP, limitMinor = 10_000,
            directCategoryIds = setOf(root.id, middle.id))
        val data = FinanceSnapshot(accounts = listOf(bank), movements = listOf(rootExpense, middleExpense, leafExpense),
            categories = listOf(root, middle, leaf), budgets = listOf(budget))
        val window = budget.window(monthEnd)

        val restored = codec.decode(codec.encode(data))
        assertEquals(budget, restored.budgets.single())
        assertEquals(listOf(rootExpense, middleExpense), restored.budgetExpenses(budget, window))
    }

    private fun day(year: Int, month: Int, number: Int): Long = LocalDate.of(year, month, number).toEpochDay()
}
