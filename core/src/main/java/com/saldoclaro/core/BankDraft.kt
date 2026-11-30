package com.saldoclaro.core

import androidx.room.Entity
import androidx.room.PrimaryKey
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

// Retained for schema compatibility with version 0.23.
@Entity(tableName = "bank_drafts")
data class BankDraft(
    @PrimaryKey val id: String,
    val sourcePackage: String,
    val receivedAt: Long,
    val amountMinor: Long,
    val currency: CurrencyCode,
    val merchant: String?,
    val resolved: Boolean = false,
)

internal val migration10To11 = object : Migration(10, 11) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            """CREATE TABLE IF NOT EXISTS bank_drafts (
                id TEXT NOT NULL PRIMARY KEY,
                sourcePackage TEXT NOT NULL,
                receivedAt INTEGER NOT NULL,
                amountMinor INTEGER NOT NULL,
                currency TEXT NOT NULL,
                merchant TEXT,
                resolved INTEGER NOT NULL
            )"""
        )
    }
}
