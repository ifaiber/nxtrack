package com.saldoclaro.domain

import com.saldoclaro.domain.model.*
import com.saldoclaro.domain.rules.*
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth

class MonthCycleTest {
    @Test
    fun closingDayIsTheDayBeforeTheNextStartAcrossYears() {
        val cycle = MonthCycle(15)
        val window = cycle.window(cycle.monthContaining(LocalDate.of(2027, 1, 14)))
        assertEquals(LocalDate.of(2026, 12, 15), window.start)
        assertEquals(LocalDate.of(2027, 1, 14), window.end)
        assertEquals(YearMonth.of(2027, 1), cycle.monthContaining(window.endExclusive))
    }

    @Test
    fun shortMonthsUseTheirOwnLastDayKeepingTheConfiguredStart() {
        val cycle = MonthCycle(31)
        val january = cycle.window(YearMonth.of(2028, 1))
        val february = cycle.window(YearMonth.of(2028, 2))
        assertEquals(LocalDate.of(2028, 2, 29), january.endExclusive)
        assertEquals(january.endExclusive, february.start)
        assertEquals(LocalDate.of(2028, 3, 31), february.endExclusive)
    }

    @Test
    fun historyChartsAndBudgetsShareTheSameWindow() {
        val first = LocalDate.of(2026, 7, 15)
        val last = LocalDate.of(2026, 8, 14)
        val cycle = MonthCycle(15)
        val window = cycle.window(YearMonth.of(2026, 7))
        val data = FinanceSnapshot(
            accounts = listOf(Account(1, "Cuenta", AccountType.BANK, CurrencyCode.COP, 0)),
            movements = listOf(first.minusDays(1), first, last, last.plusDays(1)).mapIndexed { index, date ->
                Movement(type = MovementType.EXPENSE, accountId = 1, amountMinor = (index + 1) * 100L,
                    day = date.toEpochDay())
            }
        )
        val budget = Budget(name = "Compras", currency = CurrencyCode.COP, limitMinor = 1_000)
        assertEquals(window, budget.window(last, cycle = cycle))
        assertEquals(data.movementsIn(window), data.budgetExpenses(budget, window))
        assertEquals(500L, data.categoryTotalsIn(MovementType.EXPENSE, CurrencyCode.COP, window).single().amountMinor)
        val daily = data.dailyCashFlow(window, CurrencyCode.COP)
        assertEquals(31, daily.size)
        assertEquals(200L, daily.first().expense)
        assertEquals(300L, daily.last().expense)

        val custom = budget.copy(startDay = first.plusDays(4).toEpochDay())
        assertEquals(custom.window(last), custom.window(last, cycle = cycle))
    }
}
