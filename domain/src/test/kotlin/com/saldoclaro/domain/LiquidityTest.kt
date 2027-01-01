package com.saldoclaro.domain

import com.saldoclaro.domain.model.*
import com.saldoclaro.domain.rules.*
import java.time.LocalDate
import org.junit.Assert.*
import org.junit.Test

class LiquidityTest {
    private val today = LocalDate.of(2026, 11, 27)
    private val day = today.toEpochDay()
    private val account = Account(1, "Banco", AccountType.BANK, CurrencyCode.COP, 10_000)
    private val card = Account(2, "Tarjeta", AccountType.CREDIT, CurrencyCode.COP, -4_000, creditLimitMinor = 6_000)
    private val usd = Account(3, "Dólares", AccountType.BANK, CurrencyCode.USD, 500)

    @Test
    fun computesCustomCloseAndCrossCurrencyTransferWithoutMixingBalances() {
        val moved = Movement(type = MovementType.TRANSFER, accountId = 1, amountMinor = 4_000, destinationId = 3,
            receivedMinor = 75, day = day + 2)
        val late = Movement(type = MovementType.EXPENSE, accountId = 1, amountMinor = 1_000, day = day + 3)
        val data = FinanceSnapshot(listOf(account, card, usd), listOf(moved, late))
        val result = data.liquidityProjection(RecurringState(), MonthCycle(30), today)
        assertEquals(today.plusDays(2), result.closingDay)
        assertEquals(mapOf(CurrencyCode.COP to 2_000L, CurrencyCode.USD to 575L), result.closingByCurrency)
        val bank = result.byAccount.getValue(1)
        assertEquals(10_000L, bank.currentMinor)
        assertEquals(31, bank.history.size)
        assertEquals(31, bank.forecast.size)
        assertEquals(6_000L, bank.closingMinor)
        assertEquals(5_000L, bank.forecast.last())
    }

    @Test
    fun alertsAtFirstShortfallEvenIfLaterIncomeRestoresBalanceAndUsesAvailableCredit() {
        val debit = Movement(type = MovementType.EXPENSE, accountId = 2, amountMinor = 3_000,
            day = day + 1, minuteOfDay = 9 * 60)
        val income = debit.copy(type = MovementType.INCOME, amountMinor = 4_000, minuteOfDay = 13 * 60)
        val data = FinanceSnapshot(listOf(card), listOf(income))
        val state = RecurringState(pending = listOf(PendingOccurrence(1, debit)))
        val result = data.liquidityProjection(state, MonthCycle(), today).byAccount.getValue(2)
        assertEquals(LiquidityShortage(day + 1, 1_000L), result.shortage)
        assertEquals(-3_000L, result.closingMinor)
    }

    @Test
    fun deduplicatesMovedOccurrenceAndMarksUnknownAmounts() {
        val debit = Movement(type = MovementType.EXPENSE, accountId = 1, amountMinor = 5_000, day = day)
        val registered = debit.copy(day = day - 4, occurrence = SeriesOccurrence(1, day))
        val state = RecurringState(
            rules = listOf(RecurringRule(1, debit, today.dayOfMonth, RecurrenceMode.MANUAL, remaining = 1)),
            pending = listOf(PendingOccurrence(1, debit), PendingOccurrence(2, debit.copy(amountMinor = 0),
                variableAmount = true))
        )
        val projection = FinanceSnapshot(listOf(account), listOf(registered))
            .liquidityProjection(state, MonthCycle(), today).byAccount.getValue(1)
        assertEquals(5_000L, projection.currentMinor)
        assertEquals(5_000L, projection.closingMinor)
        assertTrue(projection.hasUnknownAmounts)
        assertNull(projection.shortage)
    }

    @Test
    fun creditWithoutALimitStillProjectsTheBalanceWithoutAssumingAnOverdraft() {
        val debit = Movement(type = MovementType.EXPENSE, accountId = 2, amountMinor = 2_000, day = day + 1)
        val data = FinanceSnapshot(listOf(card.copy(creditLimitMinor = 0)), listOf(debit))
        val result = data.liquidityProjection(RecurringState(), MonthCycle(), today).byAccount.getValue(2)
        assertEquals(-6_000L, result.closingMinor)
        assertNull(result.shortage)
    }

    @Test
    fun overdueInCurrentCycleKeepsItsOriginalDateForDeduplication() {
        val debit = Movement(type = MovementType.EXPENSE, accountId = 1, amountMinor = 11_000, day = day - 4)
        val data = FinanceSnapshot(listOf(account))
        val result = data.liquidityProjection(RecurringState(pending = listOf(PendingOccurrence(1, debit))),
            MonthCycle(), today).byAccount.getValue(1)
        assertEquals(LiquidityShortage(day, 1_000, day - 4), result.shortage)
    }

    @Test
    fun alertWindowIncludesTodayAndSixFollowingDays() {
        val debit = Movement(type = MovementType.EXPENSE, accountId = 1, amountMinor = 20_000, day = day + 7)
        val projection = FinanceSnapshot(listOf(account), listOf(debit))
            .liquidityProjection(RecurringState(), MonthCycle(), today).byAccount.getValue(1)
        assertNull(projection.shortage)
        assertEquals(-10_000L, projection.forecast.last())
    }
}
