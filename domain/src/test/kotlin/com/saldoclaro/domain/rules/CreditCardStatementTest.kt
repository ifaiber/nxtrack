package com.saldoclaro.domain.rules

import com.saldoclaro.domain.model.*
import java.time.LocalDate
import org.junit.Assert.*
import org.junit.Test

class CreditCardStatementTest {
    private val card = Account(1, "Tarjeta", AccountType.CREDIT, CurrencyCode.COP, 0, statementDay = 15, paymentDay = 5)
    private val bank = Account(2, "Banco", AccountType.BANK, CurrencyCode.COP, 0)
    private var nextId = 1L

    private fun date(text: String) = LocalDate.parse(text)

    private fun purchase(day: String, amount: Long) = Movement(nextId++, MovementType.EXPENSE, 1, amount,
        day = date(day).toEpochDay())

    private fun payment(day: String, amount: Long) = Movement(nextId++, MovementType.TRANSFER, 2, amount,
        destinationId = 1, receivedMinor = amount, day = date(day).toEpochDay())

    private fun statement(
        today: String, vararg movements: Movement, account: Account = card,
        reconciliations: List<AccountReconciliation> = emptyList(),
    ) = requireNotNull(FinanceSnapshot(listOf(account, bank), movements.toList(), reconciliations = reconciliations)
        .creditCardStatement(account, date(today)))

    private fun CreditCardStatement.dates() = listOf(closeDay, dueDay, nextCloseDay).map(LocalDate::ofEpochDay)

    @Test fun thePaymentDayFollowsTheClosedStatementInTheNextMonth() {
        assertEquals(listOf(date("2027-01-15"), date("2027-02-05"), date("2027-02-15")), statement("2027-01-20").dates())
    }

    @Test fun thePaymentDayMayFallInTheClosingMonth() {
        val account = card.copy(statementDay = 5, paymentDay = 20)
        assertEquals(listOf(date("2027-01-05"), date("2027-01-20"), date("2027-02-05")),
            statement("2027-01-10", account = account).dates())
    }

    @Test fun missingDaysUseTheEndOfTheMonth() {
        val account = card.copy(statementDay = 31, paymentDay = 10)
        assertEquals(listOf(date("2027-02-28"), date("2027-03-10"), date("2027-03-31")),
            statement("2027-03-01", account = account).dates())
        assertEquals(listOf(date("2027-01-31"), date("2027-02-10"), date("2027-02-28")),
            statement("2027-02-28", account = account).dates())
        assertEquals(date("2028-02-29"), LocalDate.ofEpochDay(statement("2028-03-01", account = account).closeDay))
    }

    @Test fun statementsCrossTheYear() {
        assertEquals(listOf(date("2026-12-15"), date("2027-01-05"), date("2027-01-15")), statement("2027-01-02").dates())
    }

    @Test fun purchasesOfTheClosingDayBelongToThatStatement() {
        val moves = arrayOf(purchase("2027-01-15", 100), purchase("2027-01-16", 40), purchase("2027-01-25", 7))
        // On the closing day itself the statement of the previous month is still the last one.
        val open = statement("2027-01-15", *moves)
        assertEquals(date("2026-12-15"), LocalDate.ofEpochDay(open.closeDay))
        assertEquals(date("2027-01-15"), LocalDate.ofEpochDay(open.nextCloseDay))
        assertEquals(0L to 100L, open.dueMinor to open.unbilledMinor)
        // Movements after today are ignored.
        val closed = statement("2027-01-20", *moves)
        assertEquals(100L to 40L, closed.dueMinor to closed.unbilledMinor)
    }

    @Test fun paymentsReduceWhatIsDue() {
        val bought = purchase("2027-01-10", 100)
        val later = purchase("2027-01-16", 40)
        val partial = statement("2027-01-20", bought, later, payment("2027-01-18", 30))
        assertEquals(Triple(70L, 40L, CardPaymentStatus.DUE), Triple(partial.dueMinor, partial.unbilledMinor, partial.status))
        val total = statement("2027-01-20", bought, later, payment("2027-01-18", 100))
        assertEquals(Triple(0L, 40L, CardPaymentStatus.PAID), Triple(total.dueMinor, total.unbilledMinor, total.status))
        val over = statement("2027-01-20", bought, later, payment("2027-01-18", 500))
        assertEquals(0L to CardPaymentStatus.PAID, over.dueMinor to over.status)
    }

    @Test fun whatIsStillDueBecomesOverdueAfterTheDate() {
        val bought = purchase("2027-01-10", 100)
        assertEquals(CardPaymentStatus.DUE, statement("2027-02-05", bought).status)
        assertEquals(CardPaymentStatus.OVERDUE, statement("2027-02-06", bought).status)
    }

    @Test fun transfersOutAreBilledLikePurchases() {
        val advance = Movement(nextId++, MovementType.TRANSFER, 1, 60, destinationId = 2, receivedMinor = 60,
            day = date("2027-01-16").toEpochDay())
        val result = statement("2027-01-20", advance)
        assertEquals(0L to 60L, result.dueMinor to result.unbilledMinor)
    }

    @Test fun openingBalanceRefundsAndReconciliationsCount() {
        val owing = card.copy(openingMinor = -500)
        assertEquals(500L, statement("2027-01-20", account = owing).dueMinor)
        val refund = Movement(nextId++, MovementType.INCOME, 1, 80, day = date("2027-01-18").toEpochDay())
        assertEquals(420L, statement("2027-01-20", refund, account = owing).dueMinor)
        val reconciled = listOf(AccountReconciliation(1, 1, date("2027-01-19").toEpochDay(), -500, -450))
        assertEquals(450L, statement("2027-01-20", account = owing, reconciliations = reconciled).dueMinor)
        assertEquals(0L, statement("2027-01-20", account = card.copy(openingMinor = 200)).dueMinor)
    }

    @Test fun otherAccountsAndCardsWithoutDaysHaveNoStatement() {
        val data = FinanceSnapshot(listOf(card, bank))
        assertNull(data.creditCardStatement(bank, date("2027-01-20")))
        assertNull(data.creditCardStatement(card.copy(statementDay = null, paymentDay = null), date("2027-01-20")))
    }
}
