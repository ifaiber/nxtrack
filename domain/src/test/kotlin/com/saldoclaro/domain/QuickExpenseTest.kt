package com.saldoclaro.domain

import com.saldoclaro.domain.model.*
import com.saldoclaro.domain.rules.*
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Test

class QuickExpenseTest {
    private val today = LocalDate.of(2026, 11, 28)
    private val cop = Account(1, "COP", AccountType.BANK, CurrencyCode.COP, 0)
    private val usd = Account(2, "USD", AccountType.BANK, CurrencyCode.USD, 0)
    private val archived = cop.copy(id = 3, archived = true)
    private val food = Category("food", "Alimentación", MovementType.EXPENSE, CategoryIcon.FOOD)
    private val cafe = food.copy(id = "cafe", name = "Cafetería", parentId = food.id)
    private val home = food.copy(id = "home", name = "Casa")
    private val hidden = home.copy(id = "hidden", archived = true)
    private val descendant = home.copy(id = "descendant", parentId = hidden.id)

    @Test
    fun picksRecentActiveAccountAndRanksOnlySelectableExpenseCategories() {
        val data = FinanceSnapshot(
            accounts = listOf(cop, usd, archived),
            categories = listOf(home, food, cafe, hidden, descendant),
            movements = listOf(expense(1, usd, cafe), expense(2, usd, cafe),
                expense(3, archived, home), expense(-1, cop, home))
        )
        val options = data.quickExpenseOptions(CurrencyCode.COP, today)

        assertEquals(usd, options.preferredAccount)
        assertEquals(listOf(cop, usd), options.accounts)
        assertEquals(listOf(cafe, food, home), options.categories)
        assertEquals(listOf(cafe), options.frequentCategories)
    }

    @Test
    fun fallsBackToMainCurrencyWhenRecentExpensesAreAbsent() {
        val data = FinanceSnapshot(accounts = listOf(cop, usd), movements = listOf(expense(100, cop, home)))
        assertEquals(usd, data.quickExpenseOptions(CurrencyCode.USD, today).preferredAccount)
    }

    private fun expense(ago: Long, account: Account, category: Category) = Movement(
        type = MovementType.EXPENSE, accountId = account.id, amountMinor = 100,
        category = category.parentId ?: category.id, subcategory = category.id.takeIf { category.parentId != null },
        day = today.minusDays(ago).toEpochDay(),
    )
}
