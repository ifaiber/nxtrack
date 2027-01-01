package com.saldoclaro.domain

import com.saldoclaro.domain.model.*
import com.saldoclaro.domain.rules.*
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth

class SpendingReductionTest {
    private val cycle = MonthCycle(25)
    private val month = YearMonth.of(2026, 11)
    private val today = LocalDate.of(2026, 11, 29)
    private val start = cycle.window(month).start.toEpochDay()
    private val previous = cycle.window(month.minusMonths(1)).start.toEpochDay()
    private val cop = Account(1, "Principal", AccountType.BANK, CurrencyCode.COP, 0)
    private val usd = Account(2, "Dólares", AccountType.BANK, CurrencyCode.USD, 0)
    private val food = Category("food", "Comida", MovementType.EXPENSE, CategoryIcon.FOOD)

    @Test fun countsOnlySelectedCurrencyAndElapsedDaysInBothCycles() {
        val expense = Movement(type = MovementType.EXPENSE, accountId = cop.id, amountMinor = 100_00,
            category = food.id, day = start + 4, note = "private note")
        val data = FinanceSnapshot(
            accounts = listOf(cop, usd), categories = listOf(food),
            movements = listOf(expense, expense.copy(day = start + 5),
                expense.copy(accountId = usd.id), expense.copy(type = MovementType.TRANSFER),
                expense.copy(type = MovementType.INCOME, amountMinor = 500_00),
                expense.copy(day = previous + 4, amountMinor = 80_00),
                expense.copy(day = previous + 5, amountMinor = 120_00)),
            budgets = listOf(Budget(name = "Personal", currency = CurrencyCode.COP, limitMinor = 150_00)),
        )

        val summary = requireNotNull(data.reductionSummary(cycle, month, today, CurrencyCode.COP))

        assertEquals(today, summary.through)
        assertEquals(LocalDate.of(2026, 10, 29), summary.previousWindow.end)
        assertEquals(500_00L, summary.income)
        assertEquals(100_00L, summary.expense)
        assertEquals(80_00L, summary.previousExpense)
        assertEquals(listOf(ReductionCategory(food.name, 100_00, 80_00, 0)), summary.categories)
        assertEquals(listOf(ReductionBudget(cycle.window(month), 100_00, 150_00)), summary.budgets)
    }

    @Test fun returnsNoRequestForAnEmptyOrFuturePeriod() {
        val data = FinanceSnapshot(accounts = listOf(cop))
        assertNull(data.reductionSummary(cycle, month, today, CurrencyCode.COP))
        assertNull(data.reductionSummary(cycle, month.plusMonths(1), today, CurrencyCode.COP))
    }
}
