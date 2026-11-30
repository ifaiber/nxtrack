package com.saldoclaro.core

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test

class AccountReconciliationTest {
    private val date = LocalDate.of(2026, 11, 20)
    private val day = date.toEpochDay()
    private val account = Account(1L, "Principal", AccountType.BANK, CurrencyCode.COP, 100_000L)
    private val adjustment = AccountReconciliation(1L, account.id, day, 100_000L, 95_000L)

    @Test fun adjustmentsAffectBalancesFromTheirDateWithoutChangingCashFlow() {
        val data = FinanceSnapshot(accounts = listOf(account), reconciliations = listOf(adjustment))
        assertEquals(100_000L, data.balanceAt(account, day - 1))
        assertEquals(95_000L, data.balanceAt(account, day))
        assertEquals(95_000L, data.balance(account))
        assertEquals(DailyFlow(), data.movements.cashFlow())
    }

    @Test fun liquidityUsesAdjustmentsBeforeAndWithinTheHistoryWindow() {
        val data = FinanceSnapshot(accounts = listOf(account),
            reconciliations = listOf(adjustment, adjustment.copy(id = 2, day = day - 40,
                recordedMinor = 100_000L, statementMinor = 102_000L)))
        val projection = data.liquidityProjection(RecurringState(), MonthCycle(), date.plusDays(1)).byAccount.getValue(account.id)
        assertEquals(97_000L, projection.currentMinor)
        assertEquals(97_000L, projection.closingMinor)
    }

    @Test fun backupCanRoundTripReconciliationsAndChecksAccountReferences() {
        val data = FinanceSnapshot(accounts = listOf(account), reconciliations = listOf(adjustment))
        assertEquals(data, BackupCodec.decode(BackupCodec.encode(data)))
        assertThrows(IllegalArgumentException::class.java) {
            BackupCodec.decode(BackupCodec.encode(data.copy(accounts = emptyList())))
        }
        assertNull(reconciliationDifference(Long.MIN_VALUE, 0L))
        assertEquals(-5_000L, reconciliationDifference(100_000L, 95_000L))
    }
}
