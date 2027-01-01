package com.saldoclaro.domain

import com.saldoclaro.domain.model.*
import com.saldoclaro.domain.rules.*
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DailyBudgetAvailabilityTest {
    private val start = LocalDate.of(2026, 11, 15)
    private val end = start.plusDays(30)
    private val window = BudgetWindow(start, end)
    private val budget = Budget(name = "Servicios", currency = CurrencyCode.COP, limitMinor = 10_000,
        accountIds = setOf("1"), categoryIds = setOf("HOME"))
    private val data = FinanceSnapshot(
        accounts = listOf(
            Account(1, "Cuenta", AccountType.BANK, CurrencyCode.COP, 0),
            Account(2, "Otra cuenta", AccountType.BANK, CurrencyCode.COP, 0),
            Account(3, "Dólares", AccountType.BANK, CurrencyCode.USD, 0),
        ),
        categories = listOf(
            Category("HOME", "Hogar", MovementType.EXPENSE, CategoryIcon.HOME),
            Category("UTILITIES", "Servicios", MovementType.EXPENSE, CategoryIcon.HOME, parentId = "HOME"),
            Category("FOOD", "Alimentos", MovementType.EXPENSE, CategoryIcon.FOOD),
        ),
    )

    @Test
    fun reservesPendingAndUpcomingOnlyWithinScopeWithoutCountingPostedOccurrencesTwice() {
        val posted = expense(start.plusDays(1), 2_500).copy(
            occurrence = SeriesOccurrence(1, start.toEpochDay())
        )
        val sameOccurrence = expense(start, 3_000)
        val pending = expense(start.plusDays(3), 1_200)
        val snapshot = data.copy(movements = listOf(posted, expense(start, 900).copy(type = MovementType.TRANSFER)))
        val state = RecurringState(
            rules = listOf(
                rule(1, sameOccurrence, 1),
                rule(2, pending, 1),
                rule(3, expense(end.minusDays(1), 1_100), 2),
                rule(4, expense(end, 800), 1),
                rule(5, expense(start, 500).copy(accountId = 2), 1),
                rule(6, expense(start, 500).copy(category = "FOOD", subcategory = null), 1),
                rule(7, expense(start, 500).copy(type = MovementType.TRANSFER), 1),
                rule(8, expense(start, 1_000), 1).copy(paused = true),
                rule(9, expense(start, 1_000).copy(accountId = 3), 1),
                rule(10, expense(start, 1_000).copy(type = MovementType.INCOME), 1),
            ),
            pending = listOf(PendingOccurrence(1, sameOccurrence), PendingOccurrence(2, pending,
                reminderDay = end.plusDays(2).toEpochDay()))
        )
        val spent = snapshot.budgetExpenses(budget, window).sumOf(Movement::amountMinor)
        val available = snapshot.dailyBudgetAvailability(budget, window, start.plusDays(10), state, spent)
        assertEquals(2_500L, spent)
        assertEquals(DailyBudgetAvailability(260, 0, 2_300, false), available)
    }

    @Test
    fun showsZeroWithTotalDeficitAndFlagsExpensesWithUnknownAmounts() {
        val last = end.minusDays(1)
        val state = RecurringState(pending = listOf(
            PendingOccurrence(1, expense(last, 1_500)),
            PendingOccurrence(2, expense(last, 0), variableAmount = true),
        ))
        val result = requireNotNull(data.dailyBudgetAvailability(budget, window, last, state, 9_000))
        assertEquals(0L, result.dailyMinor)
        assertEquals(500L, result.deficitMinor)
        assertEquals(1_500L, result.scheduledMinor)
        assertTrue(result.hasUnknownAmounts)
        assertNull(data.dailyBudgetAvailability(budget, window, end, state, 9_000))
        assertNull(data.dailyBudgetAvailability(budget, window, start.minusDays(1), state, 9_000))
    }

    @Test
    fun includesTodayAndRespectsTemporaryPauseAndRemainingOccurrences() {
        val last = end.minusDays(1)
        val scheduled = rule(1, expense(last.minusDays(2), 600), 1)
            .copy(paused = true, resumeDay = last.toEpochDay())
        val state = RecurringState(rules = listOf(scheduled))
        val available = data.dailyBudgetAvailability(budget, window, last, state, 2_000)
        assertEquals(DailyBudgetAvailability(7_400, 0, 600, false), available)
    }

    @Test
    fun progressReservesRecordedFutureExpensesWithoutIncludingThemInTodaysSpent() {
        val today = end.minusDays(2)
        val posted = expense(today, 2_000)
        val future = expense(today.plusDays(1), 4_000)
        val snapshot = data.copy(movements = listOf(posted, future))
        val recurrence = RecurringState()

        val progress = snapshot.budgetProgress(budget, window, today, recurrence, defaultSmartFeatures)
        assertEquals(listOf(posted, future), progress.expenses)
        assertEquals(2_000L, progress.spentToDateMinor)
        assertEquals(budget.pace(window, today, 2_000), progress.pace)
        assertEquals(DailyBudgetAvailability(2_000, 0, 0, false), progress.dailyAvailability)

        val withoutIndicators = snapshot.budgetProgress(budget, window, today, recurrence, emptySet())
        assertEquals(2_000L, withoutIndicators.spentToDateMinor)
        assertNull(withoutIndicators.pace)
        assertNull(withoutIndicators.dailyAvailability)
    }

    private fun expense(date: LocalDate, amount: Long) = Movement(
        type = MovementType.EXPENSE, accountId = 1, amountMinor = amount,
        category = "HOME", subcategory = "UTILITIES", day = date.toEpochDay(),
    )

    private fun rule(id: Long, expense: Movement, remaining: Int) = RecurringRule(
        id = id, template = expense, anchorDay = start.dayOfMonth,
        mode = RecurrenceMode.MANUAL, frequency = RepeatFrequency.DAILY, remaining = remaining,
    )
}
