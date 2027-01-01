package com.saldoclaro.domain.rules

import com.saldoclaro.domain.model.*
import java.time.LocalDate
import org.junit.Assert.*
import org.junit.Test

class SavingsGoalTest {
    private val today = LocalDate.of(2027, 1, 31)

    private fun progress(balance: Long, goal: Long = 1_000, date: LocalDate? = null, from: LocalDate = today) =
        requireNotNull(savingsGoal(Account(1, "Meta", AccountType.SAVINGS, CurrencyCode.COP, 0,
            goalMinor = goal, goalDay = date?.toEpochDay()), balance, from))

    @Test fun savedAmountRunsFromNothingToBeyondTheGoal() {
        assertEquals(SavingsGoalProgress(1_000, 0, 1_000, 0f, null, false, false, null), progress(0))
        assertEquals(SavingsGoalProgress(1_000, 250, 750, 0.25f, null, false, false, null), progress(250))
        assertEquals(SavingsGoalProgress(1_000, 1_000, 0, 1f, null, true, false, null), progress(1_000))
        assertEquals(SavingsGoalProgress(1_000, 1_500, 0, 1f, null, true, false, null), progress(1_500))
        assertEquals(SavingsGoalProgress(1_000, 0, 1_000, 0f, null, false, false, null), progress(-400))
    }

    @Test fun monthlyContributionRoundsMonthsAndAmountsUp() {
        fun monthly(date: LocalDate, from: LocalDate = today) = progress(0, date = date, from = from).monthlyMinor
        assertEquals(1_000L, monthly(today))
        assertEquals(1_000L, monthly(LocalDate.of(2027, 2, 28)))
        assertEquals(500L, monthly(LocalDate.of(2027, 3, 1)))
        assertEquals(500L, monthly(LocalDate.of(2027, 3, 31)))
        assertEquals(334L, monthly(LocalDate.of(2027, 4, 1)))
        assertEquals(500L, monthly(LocalDate.of(2027, 3, 31), from = LocalDate.of(2027, 2, 28)))
        assertEquals(84L, monthly(LocalDate.of(2028, 1, 31)))
    }

    @Test fun aPastDateIsOverdueOnlyWhileSomethingIsMissing() {
        val yesterday = today.minusDays(1)
        assertFalse(progress(0, date = today).overdue)
        assertTrue(progress(0, date = yesterday).overdue)
        assertNull(progress(0, date = yesterday).monthlyMinor)
        assertFalse(progress(1_000, date = yesterday).overdue)
        assertNull(progress(1_000, date = today.plusYears(1)).monthlyMinor)
    }

    @Test fun accountsWithoutGoalAndCreditCardsHaveNoProgress() {
        val account = Account(1, "Meta", AccountType.BANK, CurrencyCode.COP, 0)
        assertNull(savingsGoal(account, 100, today))
        assertNull(savingsGoal(account.copy(type = AccountType.CREDIT, goalMinor = 100), 100, today))
        assertNull(savingsGoal(account.copy(type = AccountType.LOAN, goalMinor = 100), 100, today))
    }
}
