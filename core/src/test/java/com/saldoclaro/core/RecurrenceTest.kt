package com.saldoclaro.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class RecurrenceTest {
    @Test fun monthlyDatesRetainTheirAnchorAcrossShortMonths() {
        val january = day(2028, 1, 31)
        val february = RepeatFrequency.MONTHLY.next(january, 31)
        assertEquals(day(2028, 2, 29), february)
        assertEquals(day(2028, 3, 31), RepeatFrequency.MONTHLY.next(february, 31))
        assertEquals(day(2029, 2, 28), RepeatFrequency.MONTHLY.next(day(2029, 1, 31), 31))
    }

    @Test fun resumingSkipsMissedDatesButCanStillUseToday() {
        val initial = day(2026, 1, 31)
        assertEquals(day(2026, 4, 30), RepeatFrequency.MONTHLY.resume(initial, 31, day(2026, 4, 30)))
        assertEquals(day(2026, 5, 31), RepeatFrequency.MONTHLY.resume(initial, 31, day(2026, 5, 1)))
        assertEquals(initial, RepeatFrequency.MONTHLY.resume(initial, 31, day(2026, 1, 20)))
    }

    @Test fun newFrequenciesKeepTheirCalendarWhenAdvancedOrResumed() {
        val january = day(2028, 1, 31)
        assertEquals(day(2028, 2, 1), RepeatFrequency.DAILY.next(january, 31))
        assertEquals(day(2028, 2, 7), RepeatFrequency.WEEKLY.next(january, 31))
        assertEquals(day(2028, 2, 14), RepeatFrequency.EVERY_TWO_WEEKS.next(january, 31))
        assertEquals(day(2028, 2, 28), RepeatFrequency.EVERY_TWO_WEEKS.resume(january, 31, day(2028, 2, 15)))
        val leapDay = day(2028, 2, 29)
        assertEquals(day(2029, 2, 28), RepeatFrequency.YEARLY.next(leapDay, 29))
        assertEquals(day(2032, 2, 29), RepeatFrequency.YEARLY.resume(leapDay, 29, day(2032, 2, 28)))
    }

    @Test fun advancingConsumesOneOccurrenceAndKeepsItsSchedule() {
        val first = Movement(type = MovementType.EXPENSE, accountId = 1, amountMinor = 100,
            day = day(2026, 1, 31))
        val rule = RecurringRule(1, first, 31, RecurrenceMode.MANUAL, remaining = 2)
        val next = rule.advance()
        assertEquals(1, next.remaining)
        assertEquals(day(2026, 2, 28), next.template.day)
        val finished = next.advance()
        assertEquals(0, finished.remaining)
        assertEquals(day(2026, 3, 31), finished.template.day)
    }

    @Test fun lastWeekdayIsCalculatedFromEachMonthsOwnEnd() {
        val august = day(2026, 8, 31)
        val september = RepeatFrequency.MONTHLY.next(august, 31, MonthEnd.LAST_WEEKDAY)
        assertEquals(day(2026, 9, 30), september)
        val october = RepeatFrequency.MONTHLY.next(september, 31, MonthEnd.LAST_WEEKDAY)
        assertEquals(day(2026, 10, 30), october)
        assertEquals(day(2026, 11, 30), RepeatFrequency.MONTHLY.next(october, 31, MonthEnd.LAST_WEEKDAY))
        assertEquals(day(2027, 2, 26), RepeatFrequency.MONTHLY.resume(october, 31, day(2027, 2, 11), MonthEnd.LAST_WEEKDAY))
    }

    @Test fun monthEndAndVariableExpenseCanStartWithinTheCurrentMonth() {
        val rule = RepeatSettings(RecurrenceMode.MANUAL, variableAmount = true, monthEnd = MonthEnd.LAST_DAY)
        val february = rule.firstOccurrence(day(2028, 2, 10), 10)
        assertEquals(day(2028, 2, 29), february)
        assertEquals(day(2028, 3, 31), RepeatFrequency.MONTHLY.next(february, 10, MonthEnd.LAST_DAY))
        assertEquals(day(2026, 11, 30), rule.copy(monthEnd = MonthEnd.LAST_WEEKDAY)
            .firstOccurrence(day(2026, 10, 31), 31))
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
        val restored = BackupCodec.decode(BackupCodec.encode(data))
        assertEquals(data, restored)
        assertEquals(10_000L, restored.balance(account))
        val resumed = rule.resumed(requireNotNull(rule.resumeDay))
        assertEquals(day(2026, 11, 30), resumed.template.day)
        assertEquals(2, resumed.remaining)
        assertEquals(null, resumed.resumeDay)
        assertThrows(IllegalArgumentException::class.java) {
            BackupCodec.decode(BackupCodec.encode(data.copy(movements = listOf(template.copy(id = 1)))))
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
        val restored = BackupCodec.decode(BackupCodec.encode(data))
        assertEquals(data, restored)
        val projection = restored.liquidityProjection(state, MonthCycle(), LocalDate.ofEpochDay(due))
        assertTrue(projection.byAccount.getValue(source.id).hasUnknownAmounts)
        assertTrue(projection.byAccount.getValue(destination.id).hasUnknownAmounts)
        assertEquals(source.openingMinor, projection.byAccount.getValue(source.id).closingMinor)
        assertEquals(destination.openingMinor, projection.byAccount.getValue(destination.id).closingMinor)
        assertThrows(IllegalArgumentException::class.java) {
            BackupCodec.decode(BackupCodec.encode(data.copy(movements = listOf(pending.copy(id = 1)))))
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
        val restored = BackupCodec.decode(BackupCodec.encode(data))
        assertEquals(data, restored)
        assertEquals(10_000L, restored.balance(account))
        val oldJson = BackupCodec.encode(data).replace("\"version\": 4", "\"version\": 1").lineSequence().filterNot {
            listOf("frequency", "remaining", "reminderDay").any { field -> it.trimStart().startsWith("\"$field\":") }
        }.joinToString("\n")
        val old = BackupCodec.decode(oldJson)
        assertEquals(RepeatFrequency.MONTHLY, old.recurrence.rules.single().frequency)
        assertEquals(null, old.recurrence.rules.single().remaining)
        assertEquals(null, old.recurrence.pending.single().reminderDay)
        val invalid = data.copy(recurrence = RecurringState(listOf(rule), listOf(pending, pending)))
        assertThrows(IllegalArgumentException::class.java) { BackupCodec.decode(BackupCodec.encode(invalid)) }
    }

    @Test fun intervalsPreserveTheirPhaseWhenResumed() {
        val january = day(2028, 1, 31)
        assertEquals(day(2028, 2, 3), RepeatFrequency.DAILY.next(january, 31, interval = 3))
        assertEquals(day(2028, 2, 14), RepeatFrequency.WEEKLY.next(january, 31, interval = 2))
        assertEquals(day(2028, 5, 31),
            RepeatFrequency.MONTHLY.resume(january, 31, day(2028, 4, 1), interval = 2))
        val leap = day(2028, 2, 29)
        assertEquals(day(2032, 2, 29),
            RepeatFrequency.YEARLY.resume(leap, 29, day(2031, 2, 28), interval = 2))
    }

    @Test fun businessDaysSkipWeekendsAndResumeWithoutShiftingTheSeries() {
        val friday = day(2028, 2, 4)
        val sunday = day(2028, 2, 6)
        val monday = day(2028, 2, 7)
        val tuesday = day(2028, 2, 8)
        val frequency = RepeatFrequency.BUSINESS_DAYS
        assertEquals(monday, RepeatSettings(RecurrenceMode.MANUAL, frequency, firstDay = sunday).firstOccurrence(sunday, 6))
        assertEquals(monday, frequency.next(sunday, 6))
        assertEquals(tuesday, frequency.next(friday, 4, interval = 2))
        assertEquals(tuesday, frequency.resume(friday, 4, monday, interval = 2))
        assertEquals(day(2028, 2, 10), frequency.resume(friday, 4, day(2028, 2, 9), interval = 2))
    }

    @Test fun endDateIsInclusiveForProjectionAndPreservedInBackups() {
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
        assertEquals(listOf(start, end), data.scheduledOccurrences(state, start, end + 15).map { it.template.day }.toList())
        assertEquals(true, rule.advance().advance().finished)
        assertEquals(data, BackupCodec.decode(BackupCodec.encode(data)))
        val pending = PendingOccurrence(rule.id, movement.copy(day = end))
        val finished = RecurringState(listOf(rule.advance().advance()), listOf(pending))
        assertEquals(listOf(end), data.scheduledOccurrences(finished, start, end + 15).map { it.template.day }.toList())
    }

    private fun day(year: Int, month: Int, number: Int): Long = LocalDate.of(year, month, number).toEpochDay()
}
