package com.saldoclaro.domain

import com.saldoclaro.domain.model.*
import com.saldoclaro.domain.rules.*
import org.junit.Assert.*
import org.junit.Test

class AccountBalanceTest {
    @Test fun updatingCurrentBalancePreservesTheMovements() {
        val account = Account(1, "Billetera", AccountType.CASH, CurrencyCode.COP, 100_000)
        val income = Movement(1, MovementType.INCOME, 1, 50_000, day = 0)
        val expense = Movement(2, MovementType.EXPENSE, 1, 15_000, day = 0)
        val movements = listOf(income, expense)
        val original = FinanceSnapshot(listOf(account), movements)
        val net = original.balance(account) - account.openingMinor
        val updated = account.copy(openingMinor = openingForCurrentBalance(120_000, net))
        assertEquals(85_000L, updated.openingMinor)
        assertEquals(120_000L, original.copy(accounts = listOf(updated)).balance(updated))
        assertEquals(movements, original.movements)
    }

    @Test fun debtReducesCreditAvailableAndOverageRemainsVisible() {
        val account = Account(1, "Tarjeta", AccountType.CREDIT, CurrencyCode.COP, -25_000,
            creditLimitMinor = 100_000)
        assertEquals(75_000L, account.availableCredit(-25_000))
        assertEquals(-10_000L, account.availableCredit(-110_000))
        assertEquals(105_000L, account.availableCredit(5_000))
    }
}
