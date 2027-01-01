package com.saldoclaro.domain

import com.saldoclaro.domain.model.*
import com.saldoclaro.domain.rules.*
import java.time.DayOfWeek.MONDAY
import java.time.DayOfWeek.SUNDAY
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MovementFiltersTest {
    @Test fun presetsUseLocalWeekAndConfiguredMonthlyCycle() {
        val day = LocalDate.of(2024, 2, 29)
        val cycle = MonthCycle(31)
        assertEquals(DateWindow(day, day.plusDays(1)), MovementPeriod.DAY.window(day, cycle, MONDAY, null))
        assertEquals(DateWindow(day.minusDays(3), day.plusDays(4)), MovementPeriod.WEEK.window(day, cycle, MONDAY, null))
        assertEquals(DateWindow(day.minusDays(4), day.plusDays(3)), MovementPeriod.WEEK.window(day, cycle, SUNDAY, null))
        assertEquals(DateWindow(day, LocalDate.of(2024, 3, 31)), MovementPeriod.MONTH.window(day, cycle, MONDAY, null))
        assertEquals(DateWindow(LocalDate.of(2024, 1, 1), LocalDate.of(2025, 1, 1)),
            MovementPeriod.YEAR.window(day, cycle, MONDAY, null))
        assertNull(MovementPeriod.ALL.window(day, cycle, MONDAY, null))
    }

    @Test fun monthNavigationStepsBetweenShortAndLongMonths() {
        val cycle = MonthCycle(31)
        val anchor = LocalDate.of(2024, 3, 15)
        val next = MovementPeriod.MONTH.step(anchor, cycle, 1)
        val previous = MovementPeriod.MONTH.step(next, cycle, -1)
        assertEquals(LocalDate.of(2024, 3, 31), next)
        assertEquals(LocalDate.of(2024, 2, 29), previous)
    }

    @Test fun customRangeCombinesCategoryAncestorsAndAccentInsensitiveText() {
        val start = LocalDate.of(2026, 11, 1)
        val end = start.plusDays(3)
        val window = DateWindow(start, end.plusDays(1))
        val categories = listOf(
            Category("food", "Alimentación", MovementType.EXPENSE, CategoryIcon.FOOD),
            Category("groceries", "Mercado", MovementType.EXPENSE, CategoryIcon.SHOPPING, "food"),
            Category("fruit", "Frutas", MovementType.EXPENSE, CategoryIcon.FOOD, "groceries"),
            Category("leisure", "Ocio", MovementType.EXPENSE, CategoryIcon.LEISURE),
        )
        val base = Movement(1, MovementType.EXPENSE, 1, 900, category = "food",
            subcategory = "fruit", note = "Café", day = end.toEpochDay())
        val snapshot = FinanceSnapshot(
            categories = categories,
            movements = listOf(
                base.copy(id = 2, day = window.endExclusive.toEpochDay()),
                base.copy(id = 3, category = "leisure", subcategory = null),
                base,
                base.copy(id = 4, note = "Pan", day = start.toEpochDay()),
                base.copy(id = 5, subcategory = null, day = start.toEpochDay()),
            ),
        )
        val selected = MovementPeriod.CUSTOM.window(start, MonthCycle(), MONDAY, window)
        assertEquals(listOf(1L), snapshot.filterMovements(selected, "groceries", " CAFE ", snapshot::movementTitle).map(Movement::id))
        assertEquals(listOf(1L, 4L, 5L), snapshot.filterMovements(selected, "food", "Alimentacion", snapshot::movementTitle).map(Movement::id))
        assertEquals(5, snapshot.filterMovements(null, null, "", snapshot::movementTitle).size)
    }

    @Test fun searchIncludesBothTransferAccountsAndLocalizedType() {
        val account = Account(1L, "Nómina", AccountType.BANK, CurrencyCode.COP, 0)
        val savings = Account(2L, "Ahorro", AccountType.SAVINGS, CurrencyCode.COP, 0)
        val movement = Movement(1, MovementType.TRANSFER, 1, 100, destinationId = 2, day = 0)
        val snapshot = FinanceSnapshot(accounts = listOf(account, savings), movements = listOf(movement))

        listOf("nomina", "ahorro", "transfer").forEach { query ->
            assertEquals(listOf(movement), snapshot.filterMovements(null, null, query) { "Transfer" })
        }
    }

    @Test fun searchMatchesWholeOrDecimalAmountsInAnyMonth() {
        val pesos = Account(1L, "Banco", AccountType.BANK, CurrencyCode.COP, 0)
        val dollars = Account(2L, "Ahorro", AccountType.SAVINGS, CurrencyCode.USD, 0)
        fun day(month: Int) = LocalDate.of(2026, month, 10).toEpochDay()
        val lunch = Movement(1, MovementType.EXPENSE, 1, 3_850_000, day = day(1))
        val book = Movement(2, MovementType.EXPENSE, 2, 1_250, day = day(5))
        val exchange = Movement(3, MovementType.TRANSFER, 1, 40_000_000, destinationId = 2, receivedMinor = 9_905, day = day(9))
        val coins = Movement(4, MovementType.EXPENSE, 2, 50, day = day(11))
        val snapshot = FinanceSnapshot(accounts = listOf(pesos, dollars), movements = listOf(lunch, book, exchange, coins))
        fun search(query: String) = snapshot.filterMovements(null, null, query) { "" }.map(Movement::id)

        listOf("38.500", "38500", "$ 38.500", "38,500", "38.500,00").forEach { assertEquals(it, listOf(1L), search(it)) }
        assertEquals(listOf(2L), search("12,50"))
        assertEquals(listOf(3L), search("99,05"))
        assertEquals(listOf(4L), search("0,50"))
        listOf("38", "385", "3850", "$", "-38500", "38500 COP").forEach { assertEquals(it, emptyList<Long>(), search(it)) }
    }

    @Test fun searchKeepsMatchingNumbersInsideTextAndCombinesWithTheCategory() {
        val food = Category("food", "Alimentación", MovementType.EXPENSE, CategoryIcon.FOOD)
        val store = Movement(1, MovementType.EXPENSE, 1, 700, category = "food", note = "Tienda D1", day = 0)
        val taxes = Movement(2, MovementType.EXPENSE, 1, 900, note = "Predial 2025", day = 400)
        val exact = Movement(3, MovementType.EXPENSE, 1, 202_500, day = 800)
        val snapshot = FinanceSnapshot(categories = listOf(food), movements = listOf(store, taxes, exact))
        fun search(query: String, category: String? = null) =
            snapshot.filterMovements(null, category, query) { "" }.map(Movement::id)

        assertEquals(listOf(1L), search("D1"))
        assertEquals(listOf(2L, 3L), search("2025"))
        assertEquals(listOf(1L), search("7", "food"))
        assertEquals(emptyList<Long>(), search("2025", "food"))
    }
}
