package com.saldoclaro.domain

import com.saldoclaro.domain.model.*
import com.saldoclaro.domain.rules.*
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.YearMonth

class FinanceSnapshotTest {
    @Test fun payingCreditCardDoesNotDoubleCountExpense() {
        val bank = Account(1, "Banco", AccountType.BANK, CurrencyCode.COP, 100_000_00)
        val card = Account(2, "Tarjeta", AccountType.CREDIT, CurrencyCode.COP, 0)
        val month = YearMonth.of(2026, 11)
        val day = month.atDay(27).toEpochDay()
        val expense = Movement(type = MovementType.EXPENSE, accountId = card.id, amountMinor = 40_000_00,
            category = "FOOD", day = day)
        val payment = Movement(type = MovementType.TRANSFER, accountId = bank.id, amountMinor = 40_000_00,
            destinationId = card.id, receivedMinor = 40_000_00, day = day)
        val budget = Budget(name = "Comida", categoryIds = setOf("FOOD"), currency = CurrencyCode.COP, limitMinor = 80_000_00)
        val data = FinanceSnapshot(listOf(bank, card), listOf(expense, payment), listOf(budget))

        assertEquals(60_000_00L, data.balance(bank))
        assertEquals(0L, data.balance(card))
        assertEquals(40_000_00L, data.budgetExpenses(budget, budget.window(month.atDay(1))).sumOf(Movement::amountMinor))
        assertEquals(0L, data.budgetExpenses(budget, budget.window(month.plusMonths(1).atDay(1))).sumOf(Movement::amountMinor))
    }

    @Test fun transferBetweenCurrenciesPreservesBothAmounts() {
        val bank = Account(1, "Banco", AccountType.BANK, CurrencyCode.COP, 600_000_00)
        val savings = Account(2, "Ahorros", AccountType.SAVINGS, CurrencyCode.USD, 0)
        val transfer = Movement(type = MovementType.TRANSFER, accountId = bank.id, amountMinor = 420_000_00,
            destinationId = savings.id, receivedMinor = 100_00, day = 0)
        val data = FinanceSnapshot(listOf(bank, savings), listOf(transfer))

        assertEquals(180_000_00L, data.balance(bank))
        assertEquals(100_00L, data.balance(savings))
    }

    @Test fun reportUsesSelectedMonthAndCurrencyAndExcludesTransfers() {
        val cop = Account(1, "Banco", AccountType.BANK, CurrencyCode.COP, 0)
        val usd = Account(2, "Ahorros", AccountType.SAVINGS, CurrencyCode.USD, 0)
        val month = YearMonth.of(2024, 2)
        val day = month.atEndOfMonth().toEpochDay()
        val data = FinanceSnapshot(
            accounts = listOf(cop, usd),
            movements = listOf(
                Movement(type = MovementType.INCOME, accountId = cop.id, amountMinor = 200_00, day = day),
                Movement(type = MovementType.EXPENSE, accountId = cop.id, amountMinor = 50_00, day = day),
                Movement(type = MovementType.INCOME, accountId = usd.id, amountMinor = 500_00, day = day),
                Movement(type = MovementType.TRANSFER, accountId = cop.id, amountMinor = 100_00,
                    destinationId = usd.id, receivedMinor = 1_00, day = day),
                Movement(type = MovementType.EXPENSE, accountId = cop.id, amountMinor = 400_00, day = day + 1),
            )
        )

        val report = data.dailyCashFlow(month, CurrencyCode.COP)

        assertEquals(29, report.size)
        assertEquals(DailyFlow(200_00, 50_00), report.last())
        assertEquals(DailyFlow(200_00, 50_00), report.fold(DailyFlow(), DailyFlow::plus))
    }

    @Test fun categoryTotalsKeepSubcategoryExpensesUnderTheirRoot() {
        val month = YearMonth.of(2026, 11)
        val day = month.atDay(8).toEpochDay()
        val food = Category("FOOD", "Comidas", MovementType.EXPENSE, CategoryIcon.FOOD)
        val bus = Category("BUS", "Transporte", MovementType.EXPENSE, CategoryIcon.TRANSPORT)
        val salary = Category("SALARY", "Salario", MovementType.INCOME, CategoryIcon.MONEY)
        val cop = Account(1, "COP", AccountType.BANK, CurrencyCode.COP, 0)
        val usd = Account(2, "USD", AccountType.BANK, CurrencyCode.USD, 0)
        val meal = Movement(type = MovementType.EXPENSE, accountId = cop.id, amountMinor = 1000,
            category = food.id, subcategory = "RESTAURANT", day = day)
        val data = FinanceSnapshot(accounts = listOf(cop, usd), categories = listOf(food, bus, salary),
            movements = listOf(meal, meal.copy(subcategory = "MARKET", amountMinor = 2800),
                meal.copy(category = bus.id, amountMinor = 1500), meal.copy(accountId = usd.id),
                meal.copy(day = month.minusMonths(1).atDay(8).toEpochDay()),
                meal.copy(type = MovementType.TRANSFER), meal.copy(type = MovementType.INCOME, category = salary.id)))
        val expected = listOf(CategoryTotal(food.id, food.name, 3800), CategoryTotal(bus.id, bus.name, 1500))
        assertEquals(expected, data.categoryTotals(MovementType.EXPENSE, CurrencyCode.COP, month))
        assertEquals(expected.first().copy(amountMinor = 4800),
            data.categoryTotals(MovementType.EXPENSE, CurrencyCode.COP, null).first())
        assertEquals(listOf(expected.first().copy(amountMinor = 1000)),
            data.categoryTotals(MovementType.EXPENSE, CurrencyCode.USD, month))
        assertEquals(listOf(CategoryTotal(salary.id, salary.name, 1000)),
            data.categoryTotals(MovementType.INCOME, CurrencyCode.COP, month))
    }

    @Test fun decimalInputPreservesCents() {
        assertEquals(123_45L, parseMinor("123,45"))
        assertEquals(-123_45L, parseMinor("-123.45"))
        assertNull(parseMinor("123.456"))
    }
}
