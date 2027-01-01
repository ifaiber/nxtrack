package com.saldoclaro.domain

import com.saldoclaro.domain.model.*
import com.saldoclaro.domain.rules.*
import org.junit.Assert.assertEquals
import org.junit.Test

class AccountHistoryTest {
    private val account = Account(1, "Principal", AccountType.BANK, CurrencyCode.COP, 100)

    @Test fun tracksTransfersInAccountCurrencyAndReconciliationThroughToday() {
        val incoming = Movement(1, MovementType.TRANSFER, 2, 10, destinationId = account.id, receivedMinor = 500, day = 3)
        val outgoing = Movement(2, MovementType.TRANSFER, account.id, 60, externalRecipient = "Externo", day = 6)
        val expense = Movement(3, MovementType.EXPENSE, account.id, 40, day = 6)
        val future = Movement(4, MovementType.INCOME, account.id, 800, day = 10)
        val reconciliation = AccountReconciliation(1, account.id, 7, 500, 480)
        val data = FinanceSnapshot(movements = listOf(future, outgoing, incoming, expense), reconciliations = listOf(reconciliation))
        val history = data.accountHistory(account, throughDay = 8)

        assertEquals(3L, history.firstDay)
        assertEquals(listOf(expense, outgoing, incoming), history.movements)
        assertEquals(listOf(AccountBalancePoint(4, 600), AccountBalancePoint(6, 500),
            AccountBalancePoint(7, 480), AccountBalancePoint(8, 480)), history.balances(5, 8))
        assertEquals(data.balanceAt(account, 8), history.balances(5, 8).last().minor)
    }

    @Test fun emptyWindowCarriesForwardTheBalanceWithoutFutureActivity() {
        val first = Movement(1, MovementType.INCOME, account.id, 200, day = 3)
        val data = FinanceSnapshot(movements = listOf(first))
        val history = data.accountHistory(account, throughDay = 12)

        assertEquals(listOf(AccountBalancePoint(0, 100), AccountBalancePoint(2, 100)), history.balances(1, 2))
        assertEquals(listOf(AccountBalancePoint(4, 300), AccountBalancePoint(6, 300)), history.balances(5, 6))
    }
}
