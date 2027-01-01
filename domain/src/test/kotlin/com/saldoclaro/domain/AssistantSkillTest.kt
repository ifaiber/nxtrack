package com.saldoclaro.domain

import com.saldoclaro.domain.model.*
import com.saldoclaro.domain.rules.*
import com.saldoclaro.domain.assistant.*
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

class AssistantSkillTest {
    private val day = LocalDate.of(2026, 11, 29)
    private val cycle = MonthCycle(25)
    private val cop = Account(1, "Nómina", AccountType.BANK, CurrencyCode.COP, 0)
    private val usd = Account(2, "Dólares", AccountType.BANK, CurrencyCode.USD, 0)
    private val food = Category("food", "Alimentación", MovementType.EXPENSE, CategoryIcon.FOOD)
    private val market = Category("market", "Mercado", MovementType.EXPENSE, CategoryIcon.SHOPPING, parentId = food.id)
    private val base = FinanceSnapshot(accounts = listOf(cop, usd), categories = listOf(food, market))
    private val draft = AssistantProposal.Draft(MovementType.EXPENSE, "38500", day.minusDays(1), "nomina", "Mercado", "D1", null)
    private val spending = AssistantProposal.Spending(AssistantPeriod.THIS_MONTH, "alimentacion", null, null)

    @Test fun resolvesKnownFieldsToAnUnsavedDraft() {
        val result = AssistantSkill.resolve(AssistantMode.MOVEMENT, draft, base, cycle, day) as AssistantResult.Draft
        assertEquals(0L, result.movement.id)
        assertEquals(1L, result.movement.accountId)
        assertEquals(3_850_000L, result.movement.amountMinor)
        assertEquals(food.id, result.movement.category)
        assertEquals(market.id, result.movement.subcategory)
        assertEquals(emptyList<Movement>(), base.movements)
    }

    @Test fun leavesAmbiguousAndMismatchedAccountsForUserSelection() {
        val withDuplicate = base.copy(accounts = base.accounts + cop.copy(id = 3))
        val ambiguous = AssistantSkill.resolve(AssistantMode.MOVEMENT, draft, withDuplicate, cycle, day)
            as AssistantResult.Draft
        assertEquals(0L, ambiguous.movement.accountId)
        val mismatch = AssistantSkill.resolve(AssistantMode.MOVEMENT, draft.copy(currency = CurrencyCode.USD), base, cycle, day)
            as AssistantResult.Draft
        assertEquals(0L, mismatch.movement.accountId)
        assertEquals(CurrencyCode.USD, mismatch.claimedCurrency)
        assertNull(ambiguous.claimedCurrency)
    }

    @Test fun rejectsWrongCapabilitiesAndInvalidAmounts() {
        val blocked = AssistantResult.Clarify(AssistantIssue.UNSUPPORTED)
        assertEquals(blocked, AssistantSkill.resolve(AssistantMode.SPENDING, draft, base, cycle, day))
        assertEquals(blocked, AssistantSkill.resolve(AssistantMode.MOVEMENT, draft.copy(type = MovementType.TRANSFER), base, cycle, day))
        assertEquals(AssistantResult.Clarify(AssistantIssue.DETAILS),
            AssistantSkill.resolve(AssistantMode.MOVEMENT, draft.copy(amount = "-20"), base, cycle, day))
    }

    @Test fun totalsRespectFinancialMonthDescendantsCurrencyAndToday() {
        fun expense(id: Long, account: Account, date: Long, minor: Long) =
            Movement(id, MovementType.EXPENSE, account.id, minor, category = food.id, subcategory = market.id, day = date)
        val data = base.copy(movements = listOf(
            expense(1, cop, day.toEpochDay(), 4000),
            expense(2, usd, day.minusDays(1).toEpochDay(), 2000),
            expense(3, cop, day.minusDays(5).toEpochDay(), 5000),
            expense(4, cop, day.plusDays(1).toEpochDay(), 7000),
        ))
        val result = AssistantSkill.resolve(AssistantMode.SPENDING, spending, data, cycle, day) as AssistantResult.Spending
        assertEquals(mapOf(CurrencyCode.COP to 4000L, CurrencyCode.USD to 2000L), result.totals)
        assertEquals(listOf(1L, 2L), result.movements.map(Movement::id))
        assertEquals(day, result.window.end)
        val last = AssistantSkill.resolve(AssistantMode.SPENDING,
            spending.copy(period = AssistantPeriod.LAST_MONTH), data, cycle, day) as AssistantResult.Spending
        assertEquals(mapOf(CurrencyCode.COP to 5000L), last.totals)
    }

    @Test fun doesNotBroadenAnUnknownCategoryOrSendTheMaterializedLedger() {
        assertEquals(AssistantResult.Clarify(AssistantIssue.CATEGORY),
            AssistantSkill.resolve(AssistantMode.SPENDING, spending.copy(category = "Domicilios"), base, cycle, day))
        val instruction = AssistantSkill.instructions(AssistantRequest(AssistantMode.SPENDING, "My query", day))
        assertFalse(instruction.contains(cop.name))
    }
    @Test fun exposesAccountBalancesAndCategoryTreesOnlyInQueryMode() {
        val result = AssistantSkill.resolve(AssistantMode.SPENDING, AssistantProposal.Accounts("nomina", null), base, cycle, day)
            as AssistantResult.Accounts
        assertEquals(listOf(AccountBalance(cop, 0)), result.items)
        val categories = AssistantSkill.resolve(AssistantMode.SPENDING,
            AssistantProposal.Categories("alimentacion", MovementType.EXPENSE), base, cycle, day) as AssistantResult.Categories
        assertEquals(listOf("Alimentación", "Alimentación › Mercado"), categories.items.map { it.path })
        assertEquals(AssistantResult.Clarify(AssistantIssue.UNSUPPORTED),
            AssistantSkill.resolve(AssistantMode.MOVEMENT, AssistantProposal.Export, base, cycle, day))
        assertEquals(AssistantResult.Export, AssistantSkill.resolve(AssistantMode.SPENDING, AssistantProposal.Export, base, cycle, day))
    }

    @Test fun budgetsApplyTheirOwnPeriodsAndExcludeFutureMovements() {
        val budget = Budget(7, "Mercado", CurrencyCode.COP, 10000, setOf("1"), setOf(food.id))
        fun expense(id: Long, accountId: Long, date: LocalDate, amount: Long) =
            Movement(id, MovementType.EXPENSE, accountId, amount, category = food.id, day = date.toEpochDay())
        val data = base.copy(budgets = listOf(budget), movements = listOf(
            expense(1, 1, day, 3500), expense(2, 1, day.plusDays(1), 2500),
            expense(3, 1, day.minusDays(5), 1000), expense(4, 2, day, 4000),
        ))
        val query = AssistantProposal.Budgets("Mercado", null, AssistantBudgetPeriod.CURRENT)
        val current = AssistantSkill.resolve(AssistantMode.SPENDING, query, data, cycle, day) as AssistantResult.Budgets
        assertEquals(3500L, current.items.single().spentMinor)
        val previous = AssistantSkill.resolve(AssistantMode.SPENDING, query.copy(period = AssistantBudgetPeriod.PREVIOUS),
            data, cycle, day) as AssistantResult.Budgets
        assertEquals(1000L, previous.items.single().spentMinor)
    }

    @Test fun categoryCreationRequiresRegistrationModeAndRejectsDuplicates() {
        val proposal = AssistantProposal.CreateCategory("Mascotas", MovementType.EXPENSE)
        assertEquals(AssistantResult.CreateCategory("Mascotas", MovementType.EXPENSE),
            AssistantSkill.resolve(AssistantMode.MOVEMENT, proposal, base, cycle, day))
        assertEquals(AssistantResult.Clarify(AssistantIssue.CATEGORY_EXISTS),
            AssistantSkill.resolve(AssistantMode.MOVEMENT, proposal.copy(name = " alimentacion "), base, cycle, day))
        assertEquals(AssistantResult.Clarify(AssistantIssue.UNSUPPORTED),
            AssistantSkill.resolve(AssistantMode.SPENDING, proposal, base, cycle, day))
        val suggestion = AssistantSkill.resolve(AssistantMode.MOVEMENT, draft.copy(category = "Mascotas"), base, cycle, day)
            as AssistantResult.Draft
        assertEquals("Mascotas", suggestion.suggestedCategory)
        assertNull(suggestion.movement.category)
    }
}
