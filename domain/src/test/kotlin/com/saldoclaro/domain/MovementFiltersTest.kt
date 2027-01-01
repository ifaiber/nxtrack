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
}
