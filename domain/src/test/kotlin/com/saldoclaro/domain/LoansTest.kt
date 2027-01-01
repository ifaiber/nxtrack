package com.saldoclaro.domain

import com.saldoclaro.domain.assistant.*
import com.saldoclaro.domain.model.*
import com.saldoclaro.domain.rules.*
import java.time.LocalDate
import org.junit.Assert.*
import org.junit.Test

class LoansTest {
    private val today = LocalDate.of(2026, 11, 29)
    private val day = today.toEpochDay()
    private val bank = Account(1, "Banco", AccountType.BANK, CurrencyCode.COP, 1_000)
    private val ana = Account(2, "Ana", AccountType.LOAN, CurrencyCode.COP, 300)
    private val luis = Account(3, "Luis", AccountType.LOAN, CurrencyCode.COP, -500)
    private val dollars = Account(4, "Eva", AccountType.LOAN, CurrencyCode.USD, 70)
    private val food = Category("food", "Comida", MovementType.EXPENSE, CategoryIcon.FOOD)

    @Test fun totalsKeepBothSidesAndCurrenciesApart() {
        val later = Movement(type = MovementType.EXPENSE, accountId = 2, amountMinor = 100, day = day + 1)
        val data = FinanceSnapshot(listOf(bank, ana, luis, dollars, ana.copy(id = 5, archived = true)), listOf(later))
        assertEquals(mapOf(CurrencyCode.COP to LoanTotals(300, 500), CurrencyCode.USD to LoanTotals(70, 0)),
            data.loanTotals(today))
    }

    @Test fun loansAreProjectedButNeitherAddedUpNorAlerted() {
        val debit = Movement(type = MovementType.EXPENSE, accountId = 3, amountMinor = 100, day = day + 1)
        val data = FinanceSnapshot(listOf(bank, ana, luis, dollars), listOf(debit))
        val result = data.liquidityProjection(RecurringState(), MonthCycle(), today)
        assertEquals(mapOf(CurrencyCode.COP to 1_000L), result.closingByCurrency)
        assertEquals(-600L, result.byAccount.getValue(3).forecast.last())
        assertNull(result.byAccount.getValue(3).shortage)
    }

    @Test fun aLoanIsOnlyTheDefaultWhenThereIsNothingElse() {
        val recent = Movement(type = MovementType.EXPENSE, accountId = 2, amountMinor = 100, category = food.id, day = day)
        val data = FinanceSnapshot(listOf(ana, bank), listOf(recent), categories = listOf(food))
        val options = data.quickExpenseOptions(CurrencyCode.COP, today)
        assertEquals(bank, options.preferredAccount)
        assertEquals(listOf(ana, bank), options.accounts)
        assertEquals(bank, data.defaultMovementAccount())

        val onlyLoans = FinanceSnapshot(listOf(ana), categories = listOf(food))
        assertEquals(ana, onlyLoans.quickExpenseOptions(CurrencyCode.COP, today).preferredAccount)
        assertEquals(ana, onlyLoans.defaultMovementAccount())
    }

    @Test fun theAssistantOnlyUsesALoanWhenItIsNamed() {
        val data = FinanceSnapshot(listOf(bank, ana), categories = listOf(food))
        fun account(name: String?): Long {
            val proposal = AssistantProposal.Draft(MovementType.EXPENSE, "10", today, name, null, null, null)
            val result = AssistantSkill.resolve(AssistantMode.MOVEMENT, proposal, data, MonthCycle(), today)
            return (result as AssistantResult.Draft).movement.accountId
        }
        assertEquals(1L, account(null))
        assertEquals(2L, account("ana"))
    }

    @Test fun editorTransfersUseAnotherAccountOfTheSameCurrencyWhenThereIsOne() {
        val data = FinanceSnapshot(listOf(ana, bank, dollars))
        val lent = data.loanTransfer(ana, true, day, 60)
        assertEquals(1L to 2L, lent.accountId to lent.destinationId)
        assertEquals(MovementType.TRANSFER, lent.type)
        val received = data.loanTransfer(ana, false, day, 60)
        assertEquals(2L to 1L, received.accountId to received.destinationId)

        assertEquals(0L to 4L, data.loanTransfer(dollars, true, day, null).let { it.accountId to it.destinationId })
        val back = data.loanTransfer(dollars, false, day, null)
        assertEquals(4L, back.accountId)
        assertNull(back.destinationId)
        assertFalse(back.externalRecipient != null)
    }
}
