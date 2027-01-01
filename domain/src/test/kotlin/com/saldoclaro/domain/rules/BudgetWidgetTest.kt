package com.saldoclaro.domain.rules

import com.saldoclaro.domain.model.*
import java.time.LocalDate
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.fail
import org.junit.Test

class BudgetWidgetTest {
    private val today = LocalDate.of(2026, 11, 21)
    private val cycle = MonthCycle()
    private val bank = Account(1, "Banco", AccountType.BANK, CurrencyCode.COP, 0)
    private val dollars = Budget(1, "Dólares", CurrencyCode.USD, 1_000)
    private val food = Budget(2, "Comida", CurrencyCode.COP, 1_000, categoryIds = setOf("FOOD"))
    private val all = Budget(3, "Todo", CurrencyCode.COP, 10_000)
    private val data = FinanceSnapshot(accounts = listOf(bank), budgets = listOf(dollars, food, all))

    private fun FinanceSnapshot.widget(id: Long? = null, currency: CurrencyCode = CurrencyCode.COP) =
        budgetWidget(id, currency, today, cycle)

    private fun FinanceSnapshot.shown(id: Long? = null) = widget(id) as BudgetWidgetState.Shown

    private fun expense(minor: Long) =
        Movement(1, MovementType.EXPENSE, 1, minor, day = today.toEpochDay())

    @Test fun choosesTheSavedBudgetThenTheGeneralOneOfTheMainCurrency() {
        assertEquals("Comida", data.shown(id = 2).name)
        assertEquals("Todo", data.shown().name)
        assertEquals("Comida", data.copy(budgets = listOf(dollars, food)).shown().name)
        assertEquals("Dólares", data.copy(budgets = listOf(dollars)).shown().name)
        assertEquals(BudgetWidgetState.NoBudget, data.copy(budgets = emptyList()).widget())
    }

    @Test fun aSavedIdThatNoLongerExistsFallsBackToTheAutomaticChoice() {
        assertEquals("Todo", data.shown(id = 99).name)
    }

    @Test fun showsTheSameValueAsTheBadgeOfHome() {
        val spent = data.copy(movements = listOf(expense(2_000)))
        val window = all.window(today, cycle = cycle)
        val badge = spent.budgetProgress(all, window, today, RecurringState()).dailyAvailability
        assertEquals(badge, spent.shown().availability)
        assertEquals(800L, badge?.dailyMinor) // 8.000 left over the ten days up to 30 November.
    }

    @Test fun reportsTheExcessAndTheScheduledExpensesWithoutAmount() {
        val over = data.copy(
            movements = listOf(expense(12_000)),
            recurrence = RecurringState(pending = listOf(
                PendingOccurrence(1, expense(0).copy(day = today.toEpochDay() + 1), variableAmount = true),
            )),
        )
        val availability = over.shown().availability!!
        assertEquals(0L, availability.dailyMinor)
        assertEquals(2_000L, availability.deficitMinor)
        assertEquals(true, availability.hasUnknownAmounts)
    }

    @Test fun aBudgetThatHasNotStartedHasNoValue() {
        val start = today.plusDays(5)
        val later = data.copy(budgets = listOf(all.copy(startDay = start.toEpochDay())))
        assertNull(later.shown().availability)
        assertEquals(start, later.shown().start)
    }

    @Test fun theAppLockHidesEverythingWithoutReadingTheData() = runBlocking {
        val locked = AppPreferences(appLock = true, widgetBudgetId = 3)
        val state = budgetWidgetState(locked, today) { fail("The data was read"); data }
        assertEquals(BudgetWidgetState.Hidden, state)
        val open = budgetWidgetState(locked.copy(appLock = false, widgetBudgetId = 2), today) { data }
        assertEquals("Comida", (open as BudgetWidgetState.Shown).name)
    }
}
