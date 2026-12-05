package com.saldoclaro.core

import java.time.LocalDate
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ScheduledMovementTest {
    private val account = Account(1L, "Cuenta", AccountType.BANK, CurrencyCode.COP, 100_000)
    private val day = LocalDate.of(2026, 12, 5).toEpochDay()
    private val transfer = Movement(
        id = 1L, type = MovementType.TRANSFER, accountId = account.id, amountMinor = 25_000,
        day = day, minuteOfDay = 14 * 60 + 10, externalRecipient = "Proveedor",
    )

    @Test fun recurrenceWaitsForTheSelectedMinuteAndRecoversOverdueOccurrences() {
        val zone = ZoneId.of("America/Bogota")
        val due = recurrenceTime(day, transfer.minuteOfDay, zone)
        assertFalse(transfer.isDueAt(due.minusSeconds(1)))
        assertTrue(transfer.isDueAt(due))
        assertTrue(transfer.isDueAt(due.plusDays(1).minusHours(5)))
        val legacy = transfer.copy(minuteOfDay = null)
        assertFalse(legacy.isDueAt(recurrenceTime(day, DEFAULT_RECURRENCE_MINUTE - 1, zone)))
        assertTrue(legacy.isDueAt(recurrenceTime(day, DEFAULT_RECURRENCE_MINUTE, zone)))
    }

    @Test fun externalTransferDebitsOnlyTheSourceAndSurvivesBackup() {
        val other = account.copy(id = 2L, name = "Ahorros")
        val snapshot = FinanceSnapshot(accounts = listOf(account, other), movements = listOf(transfer))
        val restored = BackupCodec.decode(BackupCodec.encode(snapshot))
        assertEquals(transfer, restored.movements.single())
        assertEquals(75_000L, restored.balance(account))
        assertEquals(100_000L, restored.balance(other))
        assertFalse(transfer.copy(receivedMinor = 25_000).hasValidTransferDestination(account, null))
        assertFalse(transfer.copy(destinationId = other.id, receivedMinor = 25_000).hasValidTransferDestination(account, other))
    }
}
