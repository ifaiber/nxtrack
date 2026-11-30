package com.saldoclaro.core

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth

class BudgetTest {
    private val monthEnd = LocalDate.of(2024, 1, 31)

    @Test fun monthlyWindowsRemainAnchoredAcrossShortMonths() {
        val budget = Budget(name = "Casa", currency = CurrencyCode.COP, limitMinor = 10_000, startDay = monthEnd.toEpochDay())
        val february = LocalDate.of(2024, 2, 29)
        val march = LocalDate.of(2024, 3, 31)
        assertEquals(BudgetWindow(monthEnd, february), budget.window(february.minusDays(1)))
        assertEquals(BudgetWindow(february, march), budget.window(march.minusDays(1)))
        assertEquals(BudgetWindow(monthEnd, february), budget.window(march.minusDays(1), -1))
    }

    @Test fun budgetUsesAccountAndAnySelectedBranchWithoutCountingExpensesTwice() {
        val root = Category("root", "Casa", MovementType.EXPENSE, CategoryIcon.HOME)
        val middle = Category("middle", "Servicios", root.type, root.icon, root.id)
        val leaf = Category("leaf", "Luz", root.type, root.icon, middle.id)
        val bank = Account(1, "Banco", AccountType.BANK, CurrencyCode.COP, 0)
        val cash = Account(2, "Efectivo", AccountType.CASH, CurrencyCode.COP, 0)
        val expense = Movement(type = root.type, accountId = bank.id, amountMinor = 1500,
            category = root.id, subcategory = leaf.id, day = monthEnd.toEpochDay())
        val data = FinanceSnapshot(
            accounts = listOf(bank, cash),
            movements = listOf(expense, expense.copy(accountId = cash.id),
                expense.copy(type = MovementType.TRANSFER), expense.copy(day = monthEnd.plusDays(1).toEpochDay())),
            categories = listOf(root, middle, leaf)
        )
        val budget = Budget(name = "Servicios", currency = CurrencyCode.COP, limitMinor = 10_000,
            accountIds = setOf("1"), categoryIds = setOf(middle.id, leaf.id))
        assertEquals(listOf(expense), data.budgetExpenses(budget, budget.window(monthEnd)))
    }

    @Test fun directCategoryIncludesOnlyExpensesWithoutDeeperClassification() {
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

        assertEquals(listOf(rootExpense, middleExpense), data.budgetExpenses(budget, window))
        val mixed = budget.copy(categoryIds = setOf(middle.id), directCategoryIds = setOf(root.id))
        assertEquals(data.movements, data.budgetExpenses(mixed, window))

        val restored = BackupCodec.decode(BackupCodec.encode(data))
        assertEquals(budget, restored.budgets.single())
        assertEquals(listOf(rootExpense, middleExpense), restored.budgetExpenses(budget, window))
    }

    @Test fun monthSelectionKeepsTheConfiguredMonthlyCycle() {
        val budget = Budget(name = "Casa", currency = CurrencyCode.COP, limitMinor = 10_000)
        val month = YearMonth.of(2024, 2)
        val cycle = MonthCycle(startDay = 25)

        val reference = budget.referenceInMonth(month, LocalDate.of(2024, 3, 10), cycle)
        assertEquals(BudgetWindow(LocalDate.of(2024, 2, 25), LocalDate.of(2024, 3, 25)),
            budget.window(reference, cycle = cycle))
    }

    @Test fun monthSelectionKeepsCustomIntervalsAndStopsAtToday() {
        val budget = Budget(name = "Casa", currency = CurrencyCode.COP, limitMinor = 10_000,
            startDay = monthEnd.toEpochDay(), interval = 2, unit = BudgetUnit.WEEK)
        val today = LocalDate.of(2024, 3, 5)

        val reference = budget.referenceInMonth(YearMonth.of(2024, 2), today, MonthCycle())
        assertEquals(BudgetWindow(LocalDate.of(2024, 2, 28), LocalDate.of(2024, 3, 13)),
            budget.window(reference))
        assertEquals(today, budget.referenceInMonth(YearMonth.from(today), today, MonthCycle()))
    }

    @Test fun multiWeekWindowStopsAtTheExclusiveEnd() {
        val budget = Budget(name = "Casa", currency = CurrencyCode.COP, limitMinor = 10_000,
            startDay = monthEnd.toEpochDay(), interval = 2, unit = BudgetUnit.WEEK)
        assertEquals(BudgetWindow(monthEnd, monthEnd.plusWeeks(2)), budget.window(monthEnd.plusDays(13)))
        assertEquals(BudgetWindow(monthEnd.plusWeeks(2), monthEnd.plusWeeks(4)), budget.window(monthEnd.plusWeeks(2)))
    }
}
