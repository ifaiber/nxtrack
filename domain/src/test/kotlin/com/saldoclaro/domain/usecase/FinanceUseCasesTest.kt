package com.saldoclaro.domain.usecase

import com.saldoclaro.domain.model.*
import com.saldoclaro.domain.rules.*
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test

/** JVM port of the finance integration checks, run against an in-memory store. */
class FinanceUseCasesTest {
    @Test fun automaticCatchUp() = withFinance { verifyAutomaticCatchUp(it) }
    @Test fun manualConfirmationAndSeries() = withFinance { verifyManualConfirmationAndSeries(it) }
    @Test fun variableExpenseAndPause() = withFinance { verifyVariableExpenseAndPause(it) }
    @Test fun suggestionAndCurrentBalance() = withFinance { verifySuggestionAndCurrentBalance(it) }
    @Test fun reconciliation() = withFinance { verifyReconciliation(it) }
    @Test fun categoryDeletion() = withFinance { verifyCategoryDeletion(it) }
    @Test fun variableTransfer() = withFinance { verifyVariableTransfer(it) }
    @Test fun scheduledExternalTransfer() = withFinance { verifyScheduledExternalTransfer(it) }

    @Test fun aFailedWriteRollsBackTheWholeUseCase() = runBlocking {
        val store = FakeFinanceStore()
        val finance = prepare(store)
        val before = finance.loadSnapshot()
        store.failMovementInsert = true
        assertThrows(IllegalStateException::class.java) {
            runBlocking { finance.movements.save(expense(today()), RepeatSettings(RecurrenceMode.MANUAL)) }
        }
        assertEquals(before, finance.loadSnapshot())
    }

    @Test fun brokenRulesAreIdentifiedWithoutReadingTheirText() = withFinance { finance ->
        finance.movements.save(expense(today()))
        assertRule(FinanceRule.CATEGORY_IN_USE) { finance.categories.delete("RENT") }
        assertRule(FinanceRule.POSITIVE_AMOUNT) { finance.movements.save(expense(today()).copy(amountMinor = 0)) }
        assertRule(FinanceRule.TRANSFER_DESTINATION) {
            finance.movements.save(expense(today()).copy(type = MovementType.TRANSFER, destinationId = 1))
        }
        assertRule(FinanceRule.TODAY_OR_FUTURE) {
            finance.recurrences.schedule(expense(today()), RepeatSettings(RecurrenceMode.MANUAL, firstDay = today() - 1))
        }
        assertRule(FinanceRule.CURRENT_BALANCE) {
            finance.accounts.save(finance.loadSnapshot().accounts.single(), currentBalance = Long.MAX_VALUE)
        }
    }

    @Test fun lendingMovesMoneyWithoutSpendingIt() = runBlocking {
        val store = FakeFinanceStore()
        val finance = prepare(store)
        finance.accounts.save(Account(name = "Ana", type = AccountType.LOAN, currency = CurrencyCode.COP, openingMinor = 0))
        val date = LocalDate.of(2026, 7, 1)
        suspend fun data() = store.snapshots.load()
        fun FinanceSnapshot.money(id: Long) = balance(accountById.getValue(id))

        finance.movements.save(data().loanTransfer(data().accountById.getValue(2), true, date.toEpochDay(), null)
            .copy(amountMinor = 100, receivedMinor = 100))
        assertEquals(-100L to 100L, data().money(1) to data().money(2))
        assertEquals(LoanTotals(owedToMeMinor = 100), data().loanTotals(date).getValue(CurrencyCode.COP))
        assertEquals(DailyFlow(), data().movements.cashFlow())

        // A partial repayment, and later more than what was owed: now the user owes.
        finance.movements.save(data().loanTransfer(data().accountById.getValue(2), false, date.toEpochDay(), null)
            .copy(amountMinor = 40, receivedMinor = 40))
        assertEquals(LoanTotals(owedToMeMinor = 60), data().loanTotals(date).getValue(CurrencyCode.COP))
        finance.movements.save(data().loanTransfer(data().accountById.getValue(2), false, date.toEpochDay(), null)
            .copy(amountMinor = 90, receivedMinor = 90))
        assertEquals(LoanTotals(iOweMinor = 30), data().loanTotals(date).getValue(CurrencyCode.COP))
        assertEquals(DailyFlow(), data().movements.cashFlow())
    }

    @Test fun loansHaveNoCardOrGoalSettingsAndKeepTheirType() = runBlocking {
        val store = FakeFinanceStore()
        val finance = prepare(store)
        finance.accounts.save(Account(name = "Ana", type = AccountType.LOAN, currency = CurrencyCode.COP, openingMinor = 0,
            creditLimitMinor = 500, goalMinor = 500, goalDay = day(12, 1), statementDay = 15, paymentDay = 5))
        val loan = requireNotNull(store.accounts.find(2))
        assertEquals(listOf(0L, 0L), listOf(loan.creditLimitMinor, loan.goalMinor))
        assertEquals(listOf(null, null, null), listOf(loan.goalDay, loan.statementDay?.toLong(), loan.paymentDay?.toLong()))
        finance.accounts.save(loan.copy(name = "Ana María"))

        val bank = requireNotNull(store.accounts.find(1))
        listOf(AccountType.BANK, AccountType.CREDIT, AccountType.SAVINGS).forEach { type ->
            assertRule(FinanceRule.KEEP_LOAN_TYPE) { finance.accounts.save(loan.copy(type = type)) }
        }
        assertRule(FinanceRule.KEEP_LOAN_TYPE) { finance.accounts.save(bank.copy(type = AccountType.LOAN)) }
    }

    @Test fun savingsGoalsAreValidatedAndClearedWhenTheyDoNotApply() = runBlocking {
        val store = FakeFinanceStore()
        var today = day(7, 10)
        val finance = FinanceUseCases(store, UnusedBackupCodec, today = { today })
        fun saved() = runBlocking { requireNotNull(store.accounts.find(1)) }
        finance.accounts.save(Account(name = "Viaje", type = AccountType.SAVINGS, currency = CurrencyCode.COP,
            openingMinor = 0, goalMinor = 500, goalDay = today))
        assertEquals(500L to today, saved().goalMinor to saved().goalDay)

        assertRule(FinanceRule.SAVINGS_GOAL) { finance.accounts.save(saved().copy(goalMinor = -1)) }
        assertRule(FinanceRule.SAVINGS_GOAL) { finance.accounts.save(saved().copy(goalDay = today - 1)) }

        // The stored date expires and the account stays editable; a different past date is still rejected.
        today += 30
        finance.accounts.save(saved().copy(name = "Vacaciones"))
        assertEquals(day(7, 10), saved().goalDay)
        assertRule(FinanceRule.SAVINGS_GOAL) { finance.accounts.save(saved().copy(goalDay = today - 1)) }

        finance.accounts.save(saved().copy(goalMinor = 0))
        assertEquals(0L to null, saved().goalMinor to saved().goalDay)
        finance.accounts.save(saved().copy(goalMinor = 500, goalDay = today))
        finance.accounts.save(saved().copy(type = AccountType.CREDIT))
        assertEquals(0L to null, saved().goalMinor to saved().goalDay)
    }

    @Test fun cardDatesComeInPairsAndOnlyForCreditAccounts() = runBlocking {
        val store = FakeFinanceStore()
        val finance = FinanceUseCases(store, UnusedBackupCodec)
        val card = Account(name = "Tarjeta", type = AccountType.CREDIT, currency = CurrencyCode.COP, openingMinor = 0,
            statementDay = 15, paymentDay = 5)
        finance.accounts.save(card)
        suspend fun saved() = requireNotNull(store.accounts.find(1))
        assertEquals(15 to 5, saved().statementDay to saved().paymentDay)
        val stored = saved()
        listOf(stored.copy(paymentDay = null), stored.copy(statementDay = null), stored.copy(statementDay = 0),
            stored.copy(paymentDay = 32)).forEach { assertRule(FinanceRule.CARD_DATES) { finance.accounts.save(it) } }

        finance.accounts.save(stored.copy(type = AccountType.BANK))
        assertEquals(null to null, saved().statementDay to saved().paymentDay)
    }

    @Test fun installmentsOnlyStayOnCardExpensesAndKeepTheCardACard() = runBlocking {
        val store = FakeFinanceStore()
        val finance = prepare(store)
        finance.accounts.save(Account(name = "Tarjeta", type = AccountType.CREDIT, currency = CurrencyCode.COP, openingMinor = 0))
        val card = requireNotNull(store.accounts.find(2))
        val purchase = expense(day(7, 1)).copy(accountId = card.id, installments = 6)
        suspend fun stored() = store.snapshots.load().movements.sortedBy { it.id }

        finance.movements.save(purchase)
        finance.movements.save(purchase.copy(installments = 1))
        finance.movements.save(purchase.copy(accountId = 1, installments = 99))
        assertEquals(listOf(6, null, null), stored().map { it.installments })
        assertRule(FinanceRule.INSTALLMENTS) { finance.movements.save(purchase.copy(installments = 49)) }
        assertRule(FinanceRule.INSTALLMENTS) { finance.movements.save(purchase.copy(installments = 0)) }
        // The balance takes the whole purchase once.
        assertEquals(-2_000L, store.accounts.movementNet(card.id, day(7, 1)))

        assertRule(FinanceRule.ACCOUNT_HAS_INSTALLMENTS) { finance.accounts.save(card.copy(type = AccountType.BANK)) }
        val bought = stored().first()
        finance.movements.delete(bought)
        finance.accounts.save(card.copy(type = AccountType.BANK))
        finance.movements.restoreDeleted(bought)
        assertNull(stored().first().installments)
    }

    @Test fun templatesWithInstallmentsAlsoKeepTheCardACard() = runBlocking {
        val store = FakeFinanceStore()
        val finance = prepare(store)
        finance.accounts.save(Account(name = "Tarjeta", type = AccountType.CREDIT, currency = CurrencyCode.COP, openingMinor = 0))
        val card = requireNotNull(store.accounts.find(2))
        finance.templates.save(MovementTemplate(name = "Nevera",
            movement = expense(0).copy(accountId = card.id, installments = 12)))
        assertRule(FinanceRule.ACCOUNT_HAS_INSTALLMENTS) { finance.accounts.save(card.copy(type = AccountType.BANK)) }
    }

    @Test fun aDeletedRuleDoesNotKeepTheCardACard() = runBlocking {
        val store = FakeFinanceStore()
        val finance = prepare(store)
        finance.accounts.save(Account(name = "Tarjeta", type = AccountType.CREDIT, currency = CurrencyCode.COP, openingMinor = 0))
        val card = requireNotNull(store.accounts.find(2))
        finance.movements.save(expense(day(7, 1)).copy(accountId = card.id, installments = 3),
            RepeatSettings(RecurrenceMode.MANUAL))
        val movement = finance.loadSnapshot().movements.single()
        finance.movements.delete(movement, SeriesScope.THIS_AND_FUTURE)
        finance.recurrences.delete(requireNotNull(movement.occurrence).ruleId)

        finance.accounts.save(card.copy(type = AccountType.BANK))
        finance.loadSnapshot().validateBackup()
    }

    @Test fun seriesEditsCarryInstallments() = runBlocking {
        val store = FakeFinanceStore()
        val finance = prepare(store)
        finance.accounts.save(Account(name = "Tarjeta", type = AccountType.CREDIT, currency = CurrencyCode.COP, openingMinor = 0))
        finance.movements.save(expense(day(7, 1)).copy(accountId = 2, installments = 3),
            RepeatSettings(RecurrenceMode.MANUAL))
        suspend fun data() = store.snapshots.load()
        assertEquals(3, data().recurrence.rules.single().template.installments)

        finance.movements.edit(data().movements.single().copy(installments = 6), SeriesScope.THIS_AND_FUTURE)
        assertEquals(6, data().recurrence.rules.single().template.installments)
        // Moving the series to a bank account drops them.
        finance.movements.edit(data().movements.single().copy(accountId = 1), SeriesScope.THIS_AND_FUTURE)
        assertNull(data().recurrence.rules.single().template.installments)
    }

    @Test fun undoingADeletionRestoresTheSameSeriesOccurrenceOnlyOnce() = withFinance { finance ->
        finance.movements.save(expense(day(1, 31)), RepeatSettings(RecurrenceMode.AUTOMATIC))
        finance.recurrences.processDue(endOfDay(day(4, 30)))
        val before = finance.loadSnapshot()
        val march = before.movements.single { it.day == day(3, 31) }

        finance.movements.delete(march)
        // The schedule already moved past this date, so it must not post it again.
        finance.recurrences.processDue(endOfDay(day(4, 30)))
        assertEquals(before.movements - march, finance.loadSnapshot().movements)
        finance.movements.restoreDeleted(march)
        finance.movements.restoreDeleted(march)
        finance.recurrences.processDue(endOfDay(day(4, 30)))
        assertEquals(before, finance.loadSnapshot())

        finance.movements.delete(march)
        finance.recurrences.delete(march.occurrence!!.ruleId)
        finance.movements.restoreDeleted(march)
        assertEquals(before.movements, finance.loadSnapshot().movements)

        finance.movements.delete(before.movements.single { it.day == day(2, 28) }, SeriesScope.THIS_AND_FUTURE)
        assertEquals(listOf(day(1, 31)), finance.loadSnapshot().movements.map(Movement::day))
    }

    @Test fun undoingADeletionKeepsTheBalanceEvenIfItsAccountsWereArchived() = withFinance { finance ->
        finance.accounts.save(Account(name = "Dólares", type = AccountType.BANK, currency = CurrencyCode.USD, openingMinor = 0))
        val dollars = finance.loadSnapshot().accounts.single { it.currency == CurrencyCode.USD }
        finance.movements.save(Movement(type = MovementType.TRANSFER, accountId = 1, destinationId = dollars.id,
            amountMinor = 40_000, receivedMinor = 1_000, day = today()))
        val transfer = finance.loadSnapshot().movements.single()
        finance.movements.delete(transfer)
        finance.accounts.setArchived(1, true)
        finance.accounts.setArchived(dollars.id, true)

        finance.movements.restoreDeleted(transfer)

        val restored = finance.loadSnapshot()
        assertEquals(listOf(transfer), restored.movements)
        assertEquals(-40_000L, restored.balance(restored.accounts.single { it.id == 1L }))
        assertEquals(1_000L, restored.balance(restored.accounts.single { it.id == dollars.id }))
    }

    @Test fun undoingADeletionFailsWithoutWritingWhenSomethingItUsedIsGone() = withFinance { finance ->
        finance.categories.save(Category("FLAT", "Apartamento", MovementType.EXPENSE, CategoryIcon.HOME, "RENT"))
        finance.movements.save(expense(today()).copy(subcategory = "FLAT"))
        val movement = finance.loadSnapshot().movements.single()
        finance.movements.delete(movement)
        finance.categories.delete("FLAT")

        assertRule(FinanceRule.ACTIVE_CATEGORY) { finance.movements.restoreDeleted(movement) }
        val plain = movement.copy(subcategory = null)
        assertRule(FinanceRule.MISSING_ACCOUNT) { finance.movements.restoreDeleted(plain.copy(accountId = 99)) }
        assertRule(FinanceRule.MISSING_RULE) {
            finance.movements.restoreDeleted(plain.copy(occurrence = SeriesOccurrence(99, plain.day)))
        }
        assertEquals(emptyList<Movement>(), finance.loadSnapshot().movements)
    }

    @Test fun aDuplicatedMovementDoesNotJoinTheSeries() = withFinance { finance ->
        finance.movements.save(expense(today()), RepeatSettings(RecurrenceMode.MANUAL))
        val original = finance.loadSnapshot().movements.single()

        finance.movements.save(original.copy(id = 0, day = today()))

        val copy = finance.loadSnapshot().movements.single { it.id != original.id }
        assertEquals(null, copy.occurrence)
        assertEquals(original, finance.loadSnapshot().movements.single { it.id == original.id })
    }

    private suspend fun assertRule(rule: FinanceRule, operation: suspend () -> Unit) {
        val failure = runCatching { operation() }.exceptionOrNull()
        assertEquals(rule, (failure as? FinanceRuleException)?.rule)
    }

    private fun withFinance(checks: suspend (FinanceUseCases) -> Unit) = runBlocking { checks(prepare(FakeFinanceStore())) }

    private suspend fun prepare(store: FakeFinanceStore): FinanceUseCases {
        val finance = FinanceUseCases(store, UnusedBackupCodec)
        finance.backups.restore(FinanceSnapshot(
            accounts = listOf(Account(1, "Principal", AccountType.BANK, CurrencyCode.COP, 0)),
            categories = listOf(Category("RENT", "Arriendo", MovementType.EXPENSE, CategoryIcon.HOME))
        ))
        return finance
    }

    private suspend fun verifyScheduledExternalTransfer(finance: FinanceUseCases) {
        val scheduledDay = today()
        val movement = Movement(type = MovementType.TRANSFER, accountId = 1, amountMinor = 12_500,
            day = scheduledDay, minuteOfDay = 14 * 60 + 10, externalRecipient = "Proveedor")
        val settings = RepeatSettings(RecurrenceMode.AUTOMATIC, firstDay = scheduledDay, remaining = 1)
        finance.recurrences.schedule(movement, settings)
        val executionTime = recurrenceTime(scheduledDay, movement.minuteOfDay, ZoneId.systemDefault())
        finance.recurrences.processDue(executionTime.minusSeconds(1))
        check(finance.loadSnapshot().movements.isEmpty())
        finance.recurrences.processDue(executionTime)
        finance.recurrences.processDue(executionTime.plusMinutes(1))
        val result = finance.loadSnapshot()
        check(result.movements.single().externalRecipient == "Proveedor")
        check(result.balance(result.accounts.single()) == -12_500L)
    }

    private fun endOfDay(day: Long): ZonedDateTime =
        recurrenceTime(day, 23 * 60 + 59, ZoneId.systemDefault())

    private suspend fun verifyVariableTransfer(finance: FinanceUseCases) {
        finance.accounts.save(Account(name = "Dólares", type = AccountType.BANK, currency = CurrencyCode.USD, openingMinor = 0))
        val destination = finance.loadSnapshot().accounts.single { it.currency == CurrencyCode.USD }
        val start = today() + 1
        val template = Movement(type = MovementType.TRANSFER, accountId = 1, destinationId = destination.id,
            amountMinor = 0, day = start - 1)
        val settings = RepeatSettings(RecurrenceMode.MANUAL, firstDay = start, variableAmount = true)
        finance.recurrences.schedule(template, settings)
        finance.recurrences.processDue(endOfDay(start))
        val snapshot = finance.loadSnapshot()
        check(snapshot.movements.isEmpty())
        val pending = snapshot.recurrence.pending.single()
        check(pending.variableAmount && pending.template.receivedMinor == null)
        check(runCatching { finance.recurrences.resolve(pending.ruleId, start, pending.template.copy(amountMinor = 40_000)) }
            .exceptionOrNull() is IllegalArgumentException)
        finance.recurrences.resolve(pending.ruleId, start, pending.template.copy(amountMinor = 40_000, receivedMinor = 1_000))
        val confirmed = finance.loadSnapshot()
        check(confirmed.recurrence.pending.isEmpty())
        check(confirmed.balance(confirmed.accounts.single { it.id == 1L }) == -40_000L)
        check(confirmed.balance(destination) == 1_000L)
    }

    private suspend fun verifyCategoryDeletion(finance: FinanceUseCases) {
        val unused = Category("UNUSED", "Sin uso", MovementType.EXPENSE, CategoryIcon.GENERAL)
        val child = unused.copy(id = "CHILD", parentId = "RENT")
        finance.categories.save(unused)
        finance.categories.save(child)
        check(runCatching { finance.categories.delete("RENT") }.exceptionOrNull() is IllegalArgumentException)
        finance.categories.delete(unused.id)
        check(unused.id !in finance.loadSnapshot().categoryById)

        val posted = expense(today()).copy(subcategory = child.id)
        finance.movements.save(posted)
        check(runCatching { finance.categories.delete(child.id) }.exceptionOrNull() is IllegalArgumentException)
        val movement = finance.loadSnapshot().movements.single()
        finance.movements.delete(movement, SeriesScope.SINGLE)

        val budget = Budget(name = "Prueba", currency = CurrencyCode.COP, limitMinor = 10_000, directCategoryIds = setOf(child.id))
        finance.budgets.save(budget)
        check(runCatching { finance.categories.delete(child.id) }.exceptionOrNull() is IllegalArgumentException)
        finance.budgets.delete(finance.loadSnapshot().budgets.single())

        finance.recurrences.schedule(posted, RepeatSettings(RecurrenceMode.MANUAL, firstDay = today() + 1))
        check(runCatching { finance.categories.delete(child.id) }.exceptionOrNull() is IllegalArgumentException)
        check(child.id in finance.loadSnapshot().categoryById)
    }

    private suspend fun verifyReconciliation(finance: FinanceUseCases) {
        val day = today()
        finance.movements.save(expense(day - 1))
        check(finance.accounts.reconcile(1, day, -1_500, 0, true) == ReconciliationResult.BALANCE_CHANGED)
        check(finance.loadSnapshot().reconciliations.isEmpty())
        check(runCatching { finance.accounts.reconcile(1, day, -1_500, -1_000, false) }.isFailure)
        check(finance.accounts.reconcile(1, day, -1_500, -1_000, true) == ReconciliationResult.SAVED)
        check(finance.accounts.reconcile(1, day, -1_500, -1_000, true) == ReconciliationResult.SAVED)
        val saved = finance.loadSnapshot()
        check(saved.reconciliations.single().adjustmentMinor == -500L)
        check(saved.movements.single().amountMinor == 1_000L)
        check(saved.balanceAt(saved.accounts.single(), day - 1) == -1_000L)
        check(saved.balanceAt(saved.accounts.single(), day) == -1_500L)
        finance.backups.restore(saved)
        check(finance.loadSnapshot() == saved)
        finance.accounts.save(saved.accounts.single(), currentBalance = 500)
        check(finance.loadSnapshot().let { it.balanceAt(it.accounts.single(), day) } == 500L)
    }

    private suspend fun verifySuggestionAndCurrentBalance(finance: FinanceUseCases) {
        val today = today()
        val history = expense(today - 5)
        finance.movements.save(history)
        val future = expense(today + 1)
        finance.movements.save(future)
        finance.recurrences.schedule(history, RepeatSettings(RecurrenceMode.MANUAL, firstDay = today + 2))
        val scheduled = finance.loadSnapshot()
        check(scheduled.movements.size == 2)
        check(scheduled.recurrence.rules.single().template.day == today + 2)
        check(scheduled.movements.none { it.occurrence != null })
        finance.accounts.save(scheduled.accounts.single(), currentBalance = 4_000L)
        val adjusted = finance.loadSnapshot()
        check(adjusted.balanceAt(adjusted.accounts.single(), today) == 4_000L)
        check(adjusted.balance(adjusted.accounts.single()) == 3_000L)
    }

    private suspend fun verifyAutomaticCatchUp(finance: FinanceUseCases) {
        val original = expense(day(1, 31))
        finance.movements.save(original, RepeatSettings(RecurrenceMode.AUTOMATIC))
        coroutineScope {
            List(2) { async { finance.recurrences.processDue(endOfDay(day(4, 30))) } }.awaitAll()
        }
        val catchUp = finance.loadSnapshot()
        check(catchUp.movements.map(Movement::day).sorted() == listOf(day(1, 31), day(2, 28), day(3, 31), day(4, 30)))
        check(catchUp.movements.map { it.occurrence?.ruleId }.distinct().single() == catchUp.recurrence.rules.single().id)

        val february = catchUp.movements.single { it.day == day(2, 28) }
        finance.movements.edit(february.copy(amountMinor = 2_000), SeriesScope.THIS_AND_FUTURE)
        val edited = finance.loadSnapshot()
        check(edited.movements.associate { it.day to it.amountMinor } ==
            mapOf(day(1, 31) to 1_000L, day(2, 28) to 2_000L, day(3, 31) to 2_000L, day(4, 30) to 2_000L))

        val march = edited.movements.single { it.day == day(3, 31) }
        finance.movements.delete(march, SeriesScope.SINGLE)
        finance.recurrences.processDue(endOfDay(day(5, 31)))
        val may = finance.loadSnapshot()
        check(may.movements.none { it.day == day(3, 31) })
        check(may.movements.single { it.day == day(5, 31) }.amountMinor == 2_000L)
    }

    private suspend fun verifyManualConfirmationAndSeries(finance: FinanceUseCases) {
        finance.movements.save(expense(day(1, 15)), RepeatSettings(RecurrenceMode.MANUAL))
        finance.recurrences.processDue(endOfDay(day(4, 30)))
        val due = finance.loadSnapshot()
        check(due.movements.size == 1)
        check(due.recurrence.pending.map { it.template.day } == listOf(day(2, 15), day(3, 15), day(4, 15)))

        val march = due.recurrence.pending.single { it.template.day == day(3, 15) }
        val confirmed = march.template.copy(day = day(4, 20))
        val successes = coroutineScope {
            List(2) {
                async {
                    try {
                        finance.recurrences.resolve(march.ruleId, march.template.day, confirmed)
                        true
                    } catch (_: IllegalArgumentException) {
                        false
                    }
                }
            }.awaitAll()
        }
        check(successes.count { it } == 1)
        val saved = finance.loadSnapshot().movements.single { it.day == confirmed.day }
        check(saved.occurrence == SeriesOccurrence(march.ruleId, day(3, 15)))
        finance.movements.edit(saved.copy(amountMinor = 3_000), SeriesScope.THIS_AND_FUTURE)
        val edited = finance.loadSnapshot()
        check(edited.recurrence.pending.associate { it.template.day to it.template.amountMinor } ==
            mapOf(day(2, 15) to 1_000L, day(4, 15) to 3_000L))

        finance.movements.delete(saved, SeriesScope.THIS_AND_FUTURE)
        finance.recurrences.processDue(endOfDay(day(6, 30)))
        val stopped = finance.loadSnapshot()
        check(stopped.movements.single().day == day(1, 15))
        check(stopped.recurrence.pending.single().template.day == day(2, 15))
        check(stopped.recurrence.rules.single().remaining == 0)
    }

    private suspend fun verifyVariableExpenseAndPause(finance: FinanceUseCases) {
        finance.movements.save(expense(day(1, 5)).copy(amountMinor = 0), RepeatSettings(
            RecurrenceMode.MANUAL, remaining = 2, variableAmount = true, monthEnd = MonthEnd.LAST_WEEKDAY
        ))
        val initial = finance.loadSnapshot()
        check(initial.movements.isEmpty())
        val rule = initial.recurrence.rules.single()
        check(rule.template.day == day(1, 30))
        finance.recurrences.pause(rule.id, true, day(1, 10), day(3, 3))
        finance.recurrences.processDue(endOfDay(day(2, 28)))
        check(finance.loadSnapshot().recurrence.pending.isEmpty())
        finance.recurrences.processDue(endOfDay(day(4, 15)))
        val resumed = finance.loadSnapshot()
        check(resumed.movements.isEmpty())
        val pending = resumed.recurrence.pending.single()
        check(pending.variableAmount && pending.template.day == day(3, 31))
        check(resumed.recurrence.rules.single().remaining == 1)
        try {
            finance.recurrences.resolve(rule.id, pending.template.day, pending.template)
            error("A variable expense with no amount was posted")
        } catch (_: IllegalArgumentException) {
            check(finance.loadSnapshot().recurrence.pending.single() == pending)
        }
        finance.recurrences.resolve(rule.id, pending.template.day, pending.template.copy(amountMinor = 1_500))
        check(finance.loadSnapshot().movements.single().amountMinor == 1_500L)
        finance.recurrences.processDue(endOfDay(day(6, 30)))
        val final = finance.loadSnapshot()
        check(final.recurrence.pending.single().template.day == day(4, 30))
        check(final.recurrence.rules.single().remaining == 0)
    }

    private fun expense(day: Long) = Movement(type = MovementType.EXPENSE, accountId = 1, amountMinor = 1_000,
        category = "RENT", day = day)

    private fun day(month: Int, date: Int): Long = LocalDate.of(2026, month, date).toEpochDay()
}
