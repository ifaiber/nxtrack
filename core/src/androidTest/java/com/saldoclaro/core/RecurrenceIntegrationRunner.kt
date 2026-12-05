package com.saldoclaro.core

import android.app.Activity
import android.app.Instrumentation
import android.os.Bundle
import androidx.room.Room
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.runBlocking
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

class RecurrenceIntegrationRunner : Instrumentation() {
    override fun onCreate(arguments: Bundle?) {
        super.onCreate(arguments)
        start()
    }

    override fun onStart() {
        try {
            runBlocking {
                withRepository { verifyAutomaticCatchUp(it) }
                withRepository { verifyManualConfirmationAndSeries(it) }
                withRepository { verifyVariableExpenseAndPause(it) }
                withRepository { verifySuggestionAndCurrentBalance(it) }
                withRepository { verifyReconciliation(it) }
                withRepository { verifyCategoryDeletion(it) }
                withRepository { verifyVariableTransfer(it) }
                withRepository { verifyScheduledExternalTransfer(it) }
            }
            finish(Activity.RESULT_OK, Bundle().apply { putString("stream", "8 finance integration checks passed\n") })
        } catch (failure: Exception) {
            finish(Activity.RESULT_CANCELED, Bundle().apply { putString("stream", failure.stackTraceToString()) })
        }
    }

    private suspend fun verifyScheduledExternalTransfer(repository: FinanceRepository) {
        val scheduledDay = today()
        val movement = Movement(type = MovementType.TRANSFER, accountId = 1, amountMinor = 12_500,
            day = scheduledDay, minuteOfDay = 14 * 60 + 10, externalRecipient = "Proveedor")
        val settings = RepeatSettings(RecurrenceMode.AUTOMATIC, firstDay = scheduledDay, remaining = 1)
        repository.scheduleRecurrence(movement, settings)
        val executionTime = recurrenceTime(scheduledDay, movement.minuteOfDay, ZoneId.systemDefault())
        repository.processRecurrences(executionTime.minusSeconds(1))
        check(repository.backup().movements.isEmpty())
        repository.processRecurrences(executionTime)
        repository.processRecurrences(executionTime.plusMinutes(1))
        val result = repository.backup()
        check(result.movements.single().externalRecipient == "Proveedor")
        check(result.balance(result.accounts.single()) == -12_500L)
    }

    private fun endOfDay(day: Long): ZonedDateTime =
        recurrenceTime(day, 23 * 60 + 59, ZoneId.systemDefault())

    private suspend fun verifyVariableTransfer(repository: FinanceRepository) {
        repository.saveAccount(Account(name = "Dólares", type = AccountType.BANK, currency = CurrencyCode.USD, openingMinor = 0))
        val destination = repository.backup().accounts.single { it.currency == CurrencyCode.USD }
        val start = today() + 1
        val template = Movement(type = MovementType.TRANSFER, accountId = 1, destinationId = destination.id,
            amountMinor = 0, day = start - 1)
        val settings = RepeatSettings(RecurrenceMode.MANUAL, firstDay = start, variableAmount = true)
        repository.scheduleRecurrence(template, settings)
        repository.processRecurrences(endOfDay(start))
        val snapshot = repository.backup()
        check(snapshot.movements.isEmpty())
        val pending = snapshot.recurrence.pending.single()
        check(pending.variableAmount && pending.template.receivedMinor == null)
        check(runCatching { repository.resolveOccurrence(pending.ruleId, start, pending.template.copy(amountMinor = 40_000)) }
            .exceptionOrNull() is IllegalArgumentException)
        repository.resolveOccurrence(pending.ruleId, start, pending.template.copy(amountMinor = 40_000, receivedMinor = 1_000))
        val confirmed = repository.backup()
        check(confirmed.recurrence.pending.isEmpty())
        check(confirmed.balance(confirmed.accounts.single { it.id == 1L }) == -40_000L)
        check(confirmed.balance(destination) == 1_000L)
    }

    private suspend fun verifyCategoryDeletion(repository: FinanceRepository) {
        val unused = Category("UNUSED", "Sin uso", MovementType.EXPENSE, CategoryIcon.GENERAL)
        val child = unused.copy(id = "CHILD", parentId = "RENT")
        repository.saveCategory(unused)
        repository.saveCategory(child)
        check(runCatching { repository.deleteCategory("RENT") }.exceptionOrNull() is IllegalArgumentException)
        repository.deleteCategory(unused.id)
        check(unused.id !in repository.backup().categoryById)

        val posted = expense(today()).copy(subcategory = child.id)
        repository.saveMovement(posted)
        check(runCatching { repository.deleteCategory(child.id) }.exceptionOrNull() is IllegalArgumentException)
        val movement = repository.backup().movements.single()
        repository.deleteMovement(movement, SeriesScope.SINGLE)

        val budget = Budget(name = "Prueba", currency = CurrencyCode.COP, limitMinor = 10_000, directCategoryIds = setOf(child.id))
        repository.saveBudget(budget)
        check(runCatching { repository.deleteCategory(child.id) }.exceptionOrNull() is IllegalArgumentException)
        repository.deleteBudget(repository.backup().budgets.single())

        repository.scheduleRecurrence(posted, RepeatSettings(RecurrenceMode.MANUAL, firstDay = today() + 1))
        check(runCatching { repository.deleteCategory(child.id) }.exceptionOrNull() is IllegalArgumentException)
        check(child.id in repository.backup().categoryById)
    }

    private suspend fun verifyReconciliation(repository: FinanceRepository) {
        val day = today()
        repository.saveMovement(expense(day - 1))
        check(repository.reconcileAccount(1, day, -1_500, 0, true) == ReconciliationResult.BALANCE_CHANGED)
        check(repository.backup().reconciliations.isEmpty())
        check(runCatching { repository.reconcileAccount(1, day, -1_500, -1_000, false) }.isFailure)
        check(repository.reconcileAccount(1, day, -1_500, -1_000, true) == ReconciliationResult.SAVED)
        check(repository.reconcileAccount(1, day, -1_500, -1_000, true) == ReconciliationResult.SAVED)
        val saved = repository.backup()
        check(saved.reconciliations.single().adjustmentMinor == -500L)
        check(saved.movements.single().amountMinor == 1_000L)
        check(saved.balanceAt(saved.accounts.single(), day - 1) == -1_000L)
        check(saved.balanceAt(saved.accounts.single(), day) == -1_500L)
        repository.restore(BackupCodec.decode(BackupCodec.encode(saved)))
        check(repository.backup() == saved)
        repository.saveAccount(saved.accounts.single(), currentBalance = 500)
        check(repository.backup().let { it.balanceAt(it.accounts.single(), day) } == 500L)
    }

    private suspend fun verifySuggestionAndCurrentBalance(repository: FinanceRepository) {
        val today = today()
        val history = expense(today - 5)
        repository.saveMovement(history)
        val future = expense(today + 1)
        repository.saveMovement(future)
        repository.scheduleRecurrence(history, RepeatSettings(RecurrenceMode.MANUAL, firstDay = today + 2))
        val scheduled = repository.backup()
        check(scheduled.movements.size == 2)
        check(scheduled.recurrence.rules.single().template.day == today + 2)
        check(scheduled.movements.none { it.occurrence != null })
        repository.saveAccount(scheduled.accounts.single(), currentBalance = 4_000L)
        val adjusted = repository.backup()
        check(adjusted.balanceAt(adjusted.accounts.single(), today) == 4_000L)
        check(adjusted.balance(adjusted.accounts.single()) == 3_000L)
    }

    private suspend fun withRepository(checkRepository: suspend (FinanceRepository) -> Unit) {
        val db = Room.inMemoryDatabaseBuilder(targetContext, FinanceDatabase::class.java).build()
        try {
            val repository = RoomFinanceRepository(db)
            repository.restore(FinanceSnapshot(
                accounts = listOf(Account(1, "Principal", AccountType.BANK, CurrencyCode.COP, 0)),
                categories = listOf(Category("RENT", "Arriendo", MovementType.EXPENSE, CategoryIcon.HOME))
            ))
            checkRepository(repository)
        } finally {
            db.close()
        }
    }

    private suspend fun verifyAutomaticCatchUp(repository: FinanceRepository) {
        val original = expense(day(1, 31))
        repository.saveMovement(original, RepeatSettings(RecurrenceMode.AUTOMATIC))
        coroutineScope {
            List(2) { async { repository.processRecurrences(endOfDay(day(4, 30))) } }.awaitAll()
        }
        val catchUp = repository.backup()
        check(catchUp.movements.map(Movement::day).sorted() == listOf(day(1, 31), day(2, 28), day(3, 31), day(4, 30)))
        check(catchUp.movements.map { it.occurrence?.ruleId }.distinct().single() == catchUp.recurrence.rules.single().id)

        val february = catchUp.movements.single { it.day == day(2, 28) }
        repository.editMovement(february.copy(amountMinor = 2_000), SeriesScope.THIS_AND_FUTURE)
        val edited = repository.backup()
        check(edited.movements.associate { it.day to it.amountMinor } ==
            mapOf(day(1, 31) to 1_000L, day(2, 28) to 2_000L, day(3, 31) to 2_000L, day(4, 30) to 2_000L))

        val march = edited.movements.single { it.day == day(3, 31) }
        repository.deleteMovement(march, SeriesScope.SINGLE)
        repository.processRecurrences(endOfDay(day(5, 31)))
        val may = repository.backup()
        check(may.movements.none { it.day == day(3, 31) })
        check(may.movements.single { it.day == day(5, 31) }.amountMinor == 2_000L)
    }

    private suspend fun verifyManualConfirmationAndSeries(repository: FinanceRepository) {
        repository.saveMovement(expense(day(1, 15)), RepeatSettings(RecurrenceMode.MANUAL))
        repository.processRecurrences(endOfDay(day(4, 30)))
        val due = repository.backup()
        check(due.movements.size == 1)
        check(due.recurrence.pending.map { it.template.day } == listOf(day(2, 15), day(3, 15), day(4, 15)))

        val march = due.recurrence.pending.single { it.template.day == day(3, 15) }
        val confirmed = march.template.copy(day = day(4, 20))
        val successes = coroutineScope {
            List(2) {
                async {
                    try {
                        repository.resolveOccurrence(march.ruleId, march.template.day, confirmed)
                        true
                    } catch (_: IllegalArgumentException) {
                        false
                    }
                }
            }.awaitAll()
        }
        check(successes.count { it } == 1)
        val saved = repository.backup().movements.single { it.day == confirmed.day }
        check(saved.occurrence == SeriesOccurrence(march.ruleId, day(3, 15)))
        repository.editMovement(saved.copy(amountMinor = 3_000), SeriesScope.THIS_AND_FUTURE)
        val edited = repository.backup()
        check(edited.recurrence.pending.associate { it.template.day to it.template.amountMinor } ==
            mapOf(day(2, 15) to 1_000L, day(4, 15) to 3_000L))
        check(edited == BackupCodec.decode(BackupCodec.encode(edited)))

        repository.deleteMovement(saved, SeriesScope.THIS_AND_FUTURE)
        repository.processRecurrences(endOfDay(day(6, 30)))
        val stopped = repository.backup()
        check(stopped.movements.single().day == day(1, 15))
        check(stopped.recurrence.pending.single().template.day == day(2, 15))
        check(stopped.recurrence.rules.single().remaining == 0)
    }

    private suspend fun verifyVariableExpenseAndPause(repository: FinanceRepository) {
        repository.saveMovement(expense(day(1, 5)).copy(amountMinor = 0), RepeatSettings(
            RecurrenceMode.MANUAL, remaining = 2, variableAmount = true, monthEnd = MonthEnd.LAST_WEEKDAY
        ))
        val initial = repository.backup()
        check(initial.movements.isEmpty())
        val rule = initial.recurrence.rules.single()
        check(rule.template.day == day(1, 30))
        repository.pauseRecurrence(rule.id, true, day(1, 10), day(3, 3))
        repository.processRecurrences(endOfDay(day(2, 28)))
        check(repository.backup().recurrence.pending.isEmpty())
        repository.processRecurrences(endOfDay(day(4, 15)))
        val resumed = repository.backup()
        check(resumed.movements.isEmpty())
        val pending = resumed.recurrence.pending.single()
        check(pending.variableAmount && pending.template.day == day(3, 31))
        check(resumed.recurrence.rules.single().remaining == 1)
        try {
            repository.resolveOccurrence(rule.id, pending.template.day, pending.template)
            error("A variable expense with no amount was posted")
        } catch (_: IllegalArgumentException) {
            check(repository.backup().recurrence.pending.single() == pending)
        }
        repository.resolveOccurrence(rule.id, pending.template.day, pending.template.copy(amountMinor = 1_500))
        check(repository.backup().movements.single().amountMinor == 1_500L)
        repository.processRecurrences(endOfDay(day(6, 30)))
        val final = repository.backup()
        check(final.recurrence.pending.single().template.day == day(4, 30))
        check(final.recurrence.rules.single().remaining == 0)
    }

    private fun expense(day: Long) = Movement(type = MovementType.EXPENSE, accountId = 1, amountMinor = 1_000,
        category = "RENT", day = day)

    private fun day(month: Int, date: Int): Long = LocalDate.of(2026, month, date).toEpochDay()
}
