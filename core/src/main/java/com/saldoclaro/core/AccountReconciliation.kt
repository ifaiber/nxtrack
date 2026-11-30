package com.saldoclaro.core

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Ignore
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import java.time.LocalDate

@Entity(
    tableName = "account_reconciliations",
    foreignKeys = [ForeignKey(entity = Account::class, parentColumns = ["id"],
        childColumns = ["accountId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index(value = ["accountId", "day"])],
)
data class AccountReconciliation(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val accountId: Long,
    val day: Long,
    val recordedMinor: Long,
    val statementMinor: Long,
) {
    @get:Ignore
    val adjustmentMinor: Long get() = statementMinor - recordedMinor
}

enum class ReconciliationResult { SAVED, BALANCE_CHANGED }

fun reconciliationDifference(recordedMinor: Long, statementMinor: Long): Long? {
    if (statementMinor !in -MAX_MINOR..MAX_MINOR ||
        recordedMinor !in (statementMinor - 2 * MAX_MINOR)..(statementMinor + 2 * MAX_MINOR)
    ) return null
    return statementMinor - recordedMinor
}

internal val firstReconciliationDay = LocalDate.of(1, 1, 1).toEpochDay()

internal val migration11To12 = object : Migration(11, 12) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS account_reconciliations (
                id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                accountId INTEGER NOT NULL,
                day INTEGER NOT NULL,
                recordedMinor INTEGER NOT NULL,
                statementMinor INTEGER NOT NULL,
                FOREIGN KEY(accountId) REFERENCES accounts(id) ON UPDATE NO ACTION ON DELETE CASCADE
            )
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS index_account_reconciliations_accountId_day ON account_reconciliations (accountId, day)")
    }
}
