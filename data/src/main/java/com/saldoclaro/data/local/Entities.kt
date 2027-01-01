package com.saldoclaro.data.local

import androidx.room.ColumnInfo
import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.saldoclaro.domain.model.*

// Table definitions of schema 16. Constructors have no defaults so that mappers must provide every column.

@Entity(tableName = "categories", indices = [Index("parentId")])
internal data class CategoryEntity(
    @PrimaryKey val id: String,
    val name: String,
    val type: MovementType,
    val icon: IconGlyph,
    val parentId: String?,
    val archived: Boolean,
    val iconColor: IconBackground?,
)

@Entity(tableName = "accounts")
internal data class AccountEntity(
    @PrimaryKey(autoGenerate = true) val id: Long,
    val name: String,
    val type: AccountType,
    val currency: CurrencyCode,
    val openingMinor: Long,
    val archived: Boolean,
    @ColumnInfo(defaultValue = "0") val creditLimitMinor: Long,
    @ColumnInfo(defaultValue = "''") val details: String,
    val icon: IconGlyph?,
    val iconColor: IconBackground?,
)

internal data class SeriesOccurrenceEntity(val ruleId: Long, val scheduledDay: Long)

@Entity(
    tableName = "movements",
    foreignKeys = [
        ForeignKey(entity = AccountEntity::class, parentColumns = ["id"], childColumns = ["accountId"]),
        ForeignKey(entity = AccountEntity::class, parentColumns = ["id"], childColumns = ["destinationId"]),
    ],
    indices = [
        Index("accountId"), Index("destinationId"), Index("day"),
        Index(value = ["series_ruleId", "series_scheduledDay"], unique = true)
    ]
)
internal data class MovementEntity(
    @PrimaryKey(autoGenerate = true) val id: Long,
    val type: MovementType,
    val accountId: Long,
    val amountMinor: Long,
    val destinationId: Long?,
    val receivedMinor: Long?,
    val category: String?,
    val subcategory: String?,
    val minuteOfDay: Int?,
    val note: String,
    val day: Long,
    @Embedded(prefix = "series_") val occurrence: SeriesOccurrenceEntity?,
    val externalRecipient: String?,
)

@Entity(tableName = "budgets")
internal data class BudgetEntity(
    @PrimaryKey(autoGenerate = true) val id: Long,
    val name: String,
    val currency: CurrencyCode,
    val limitMinor: Long,
    val accountIds: Set<String>,
    val categoryIds: Set<String>,
    val startDay: Long?,
    val interval: Int,
    val unit: BudgetUnit,
    @ColumnInfo(defaultValue = "''") val directCategoryIds: Set<String>,
)

@Entity(tableName = "recurring_rules")
internal data class RecurringRuleEntity(
    @PrimaryKey(autoGenerate = true) val id: Long,
    @Embedded(prefix = "template_") val template: MovementEntity,
    val anchorDay: Int,
    val mode: RecurrenceMode,
    val paused: Boolean,
    @ColumnInfo(defaultValue = "'MONTHLY'") val frequency: RepeatFrequency,
    val remaining: Int?,
    @ColumnInfo(defaultValue = "0") val deleted: Boolean,
    @ColumnInfo(defaultValue = "0") val variableAmount: Boolean,
    @ColumnInfo(defaultValue = "'FIXED_DAY'") val monthEnd: MonthEnd,
    val resumeDay: Long?,
    @ColumnInfo(defaultValue = "1") val interval: Int,
    val endDay: Long?,
)

@Entity(
    tableName = "recurring_pending",
    primaryKeys = ["ruleId", "template_day"],
    foreignKeys = [ForeignKey(entity = RecurringRuleEntity::class, parentColumns = ["id"],
        childColumns = ["ruleId"], onDelete = ForeignKey.CASCADE)]
)
internal data class PendingOccurrenceEntity(
    val ruleId: Long,
    @Embedded(prefix = "template_") val template: MovementEntity,
    val reminderDay: Long?,
    @ColumnInfo(defaultValue = "0") val variableAmount: Boolean,
)

// Retained for schema compatibility with version 0.23.
@Entity(tableName = "bank_drafts")
internal data class BankDraftEntity(
    @PrimaryKey val id: String,
    val sourcePackage: String,
    val receivedAt: Long,
    val amountMinor: Long,
    val currency: CurrencyCode,
    val merchant: String?,
    val resolved: Boolean,
)

@Entity(
    tableName = "account_reconciliations",
    foreignKeys = [ForeignKey(entity = AccountEntity::class, parentColumns = ["id"],
        childColumns = ["accountId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index(value = ["accountId", "day"])],
)
internal data class AccountReconciliationEntity(
    @PrimaryKey(autoGenerate = true) val id: Long,
    val accountId: Long,
    val day: Long,
    val recordedMinor: Long,
    val statementMinor: Long,
)

@Entity(tableName = "movement_templates")
internal data class MovementTemplateEntity(
    @PrimaryKey(autoGenerate = true) val id: Long,
    val name: String,
    @Embedded(prefix = "details_") val movement: MovementEntity,
)
