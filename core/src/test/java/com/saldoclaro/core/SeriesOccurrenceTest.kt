package com.saldoclaro.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import java.time.LocalDate

class SeriesOccurrenceTest {
    private val first = LocalDate.of(2026, 2, 28).toEpochDay()
    private val next = LocalDate.of(2026, 3, 31).toEpochDay()
    private val original = Movement(id = 1, type = MovementType.EXPENSE, accountId = 1, amountMinor = 1_000,
        category = "RENT", day = first, occurrence = SeriesOccurrence(4, first))

    @Test fun futureEditsKeepDatesLinksAndIndependentNotes() {
        val later = original.copy(id = 2, day = next + 2, occurrence = SeriesOccurrence(4, next), note = "Pago parcial")
        val edits = MovementEdits(original, original.copy(amountMinor = 2_000, day = next + 3))
        assertEquals(later.copy(amountMinor = 2_000), edits.applyTo(later))
    }

    @Test fun backupKeepsSeriesIdentityAfterChangingActualMovementDate() {
        val snapshot = snapshotWith(original.copy(day = next + 2))
        assertEquals(snapshot, BackupCodec.decode(BackupCodec.encode(snapshot)))
    }

    @Test fun backupRejectsDuplicateOccurrencesAndMissingRules() {
        val snapshot = snapshotWith(original)
        val duplicate = snapshot.copy(movements = listOf(original, original.copy(id = 2)))
        assertThrows(IllegalArgumentException::class.java) { BackupCodec.decode(BackupCodec.encode(duplicate)) }
        val missingRule = snapshot.copy(recurrence = RecurringState())
        assertThrows(IllegalArgumentException::class.java) { BackupCodec.decode(BackupCodec.encode(missingRule)) }
    }

    @Test fun removedRuleKeepsHistoricalSeriesLinksInBackups() {
        val snapshot = snapshotWith(original)
        val deletedRule = snapshot.recurrence.rules.single().copy(deleted = true, remaining = 0)
        val saved = snapshot.copy(recurrence = RecurringState(rules = listOf(deletedRule)))
        assertEquals(saved, BackupCodec.decode(BackupCodec.encode(saved)))
    }

    private fun snapshotWith(movement: Movement): FinanceSnapshot = FinanceSnapshot(
        accounts = listOf(Account(1, "Principal", AccountType.BANK, CurrencyCode.COP, 0)),
        categories = listOf(Category("RENT", "Arriendo", MovementType.EXPENSE, CategoryIcon.HOME)),
        movements = listOf(movement),
        recurrence = RecurringState(rules = listOf(RecurringRule(
            id = 4, template = original.copy(id = 0, day = next, occurrence = null),
            anchorDay = 31, mode = RecurrenceMode.MANUAL
        )))
    )
}
