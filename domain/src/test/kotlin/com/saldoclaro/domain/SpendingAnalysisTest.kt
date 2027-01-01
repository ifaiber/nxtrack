package com.saldoclaro.domain

import com.saldoclaro.domain.model.*
import com.saldoclaro.domain.rules.*
import java.time.LocalDate
import java.time.YearMonth
import org.junit.Assert.*
import org.junit.Test

class SpendingAnalysisTest {
    private val account = Account(1, "Banco", AccountType.BANK, CurrencyCode.COP, 0)
    private val usd = account.copy(id = 2, currency = CurrencyCode.USD)
    private val category = Category("HOME", "Hogar", MovementType.EXPENSE, CategoryIcon.HOME)
    private val snapshot = FinanceSnapshot(accounts = listOf(account, usd), categories = listOf(category))
    private val today = LocalDate.of(2026, 11, 24)
    private val day = today.toEpochDay()

    @Test
    fun comparisonsUseEquivalentPortionOfConfiguredCycleAndCountActiveZeroPeriods() {
        val actual = expense("2026-08-22", 300)
        val other = expense("2026-09-29", 9_000)
        val current = expense("2026-11-22", 200)
        val misleading = expense("2026-11-25", 8_000)
        val data = snapshot.copy(movements = listOf(actual, other, current, misleading,
            other.copy(day = current.day, accountId = 2)))
        val result = data.spendingAnalysis(MonthCycle(20), YearMonth.of(2026, 11), today, CurrencyCode.COP, 250)
        val comparison = result.comparisons.getValue(category.id)
        assertEquals(3, comparison.periods)
        assertEquals(100.0, comparison.averageMinor, 0.0)
        assertEquals(1.0, comparison.change!!, 0.0)
        assertEquals(SmallExpenses(1, 200), result.smallExpenses)
    }

    @Test
    fun optionalInsightsCanBeDisabledIndependentlyOfRecordedCashFlow() {
        val data = snapshot.copy(movements = listOf(expense("2026-10-21", 100), expense("2026-11-22", 200)))
        val cycle = MonthCycle()
        val month = YearMonth.from(today)
        val comparisonsOnly = data.spendingAnalysis(cycle, month, today, CurrencyCode.COP, 300,
            includeSmallExpenses = false)
        assertEquals(SmallExpenses(0, 0), comparisonsOnly.smallExpenses)
        assertEquals(1.0, comparisonsOnly.comparisons.getValue(category.id).change!!, 0.0)

        val smallExpensesOnly = data.spendingAnalysis(cycle, month, today, CurrencyCode.COP, 300,
            includeComparisons = false)
        assertTrue(smallExpensesOnly.comparisons.isEmpty())
        assertEquals(SmallExpenses(1, 200), smallExpensesOnly.smallExpenses)
        assertEquals(comparisonsOnly.mix.cashFlow, smallExpensesOnly.mix.cashFlow)
    }

    @Test
    fun separatesRecurringExpensesAndLeavesSavingsUndefinedWithoutIncome() {
        val fixed = expense("2026-11-22", 7_000).copy(occurrence = SeriesOccurrence(3, day))
        val small = expense("2026-11-23", 300)
        val transfer = small.copy(type = MovementType.TRANSFER, destinationId = 2, receivedMinor = 1)
        val data = snapshot.copy(movements = listOf(fixed, small, transfer))
        val result = data.spendingAnalysis(MonthCycle(), YearMonth.from(today), today, CurrencyCode.COP, 10_000)
        assertEquals(7_000L, result.mix.recurringMinor)
        assertEquals(300L, result.mix.unlinkedMinor)
        assertNull(result.mix.savingsShare)
        assertTrue(result.comparisons.isEmpty())
        assertEquals(SmallExpenses(1, 300), result.smallExpenses)
    }

    @Test
    fun suggestionsUseThreeConsistentMonthsAndSkipAlreadyScheduledExpenses() {
        val expenses = listOf(expense("2026-09-20", 100, "Café / Internet"),
            expense("2026-10-21", 110, "CAFE INTERNET"), expense("2026-11-20", 106, "Café Internet"))
        val data = snapshot.copy(movements = expenses)
        val result = data.recurrenceSuggestions(RecurringState(), CurrencyCode.COP, today).single()
        assertEquals(RecurrenceMode.MANUAL, result.settings.mode)
        assertEquals(LocalDate.of(2026, 12, 20).toEpochDay(), result.settings.firstDay)
        val rule = RecurringRule(id = 1, template = expenses.last(), anchorDay = 20, mode = RecurrenceMode.MANUAL)
        assertTrue(data.recurrenceSuggestions(RecurringState(rules = listOf(rule)), CurrencyCode.COP, today).isEmpty())
        assertTrue(data.copy(movements = expenses.drop(1)).recurrenceSuggestions(RecurringState(), CurrencyCode.COP, today).isEmpty())
    }

    @Test
    fun paceUsesInclusiveDaysAndFifteenPercentagePoints() {
        val start = LocalDate.of(2026, 11, 1)
        val window = DateWindow(start, start.plusDays(20))
        val date = start.plusDays(9)
        val budget = Budget(name = "Hogar", currency = CurrencyCode.COP, limitMinor = 100)
        assertEquals(BudgetPace(.5f, PaceStatus.ON_TRACK), budget.pace(window, date, 50))
        assertEquals(PaceStatus.CAUTION, budget.pace(window, date, 65)?.status)
        assertEquals(PaceStatus.FAST, budget.pace(window, date, 66)?.status)
        assertNull(budget.pace(window, window.endExclusive, 90))
    }

    private fun expense(date: String, amount: Long, note: String = "") = Movement(
        type = MovementType.EXPENSE, accountId = 1, amountMinor = amount, category = category.id,
        note = note, day = LocalDate.parse(date).toEpochDay()
    )
}
