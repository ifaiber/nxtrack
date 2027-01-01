package com.saldoclaro.data.local

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.TypeConverters

@Database(entities = [AccountEntity::class, MovementEntity::class, BudgetEntity::class, CategoryEntity::class, RecurringRuleEntity::class, PendingOccurrenceEntity::class, BankDraftEntity::class, AccountReconciliationEntity::class, MovementTemplateEntity::class], version = 16)
@TypeConverters(BudgetConverters::class, IconAppearanceConverters::class)
internal abstract class FinanceDatabase : RoomDatabase() {
    abstract fun finance(): FinanceDao
    abstract fun recurrences(): RecurrenceDao
    abstract fun movementTemplates(): MovementTemplateDao
}
