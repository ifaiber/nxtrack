package com.saldoclaro.data.local

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
internal interface FinanceDao {
    @Query("SELECT * FROM accounts ORDER BY archived, id")
    fun accounts(): Flow<List<AccountEntity>>

    @Query("SELECT * FROM movements ORDER BY day DESC, minuteOfDay DESC, id DESC")
    fun movements(): Flow<List<MovementEntity>>

    @Query("SELECT * FROM budgets ORDER BY id")
    fun budgets(): Flow<List<BudgetEntity>>

    @Query("SELECT * FROM categories ORDER BY archived, name COLLATE NOCASE")
    fun categories(): Flow<List<CategoryEntity>>

    @Query("SELECT * FROM accounts ORDER BY archived, id")
    suspend fun backupAccounts(): List<AccountEntity>

    @Query("SELECT * FROM movements ORDER BY day DESC, minuteOfDay DESC, id DESC")
    suspend fun backupMovements(): List<MovementEntity>

    @Query("SELECT * FROM budgets ORDER BY id")
    suspend fun backupBudgets(): List<BudgetEntity>

    @Query("SELECT * FROM categories ORDER BY archived, name COLLATE NOCASE")
    suspend fun backupCategories(): List<CategoryEntity>

    @Query("DELETE FROM movements") suspend fun clearMovements()
    @Query("DELETE FROM budgets") suspend fun clearBudgets()
    @Query("DELETE FROM accounts") suspend fun clearAccounts()
    @Query("DELETE FROM categories") suspend fun clearCategories()

    @Insert suspend fun restoreAccounts(accounts: List<AccountEntity>)
    @Insert suspend fun restoreCategories(categories: List<CategoryEntity>)
    @Insert suspend fun restoreMovements(movements: List<MovementEntity>)
    @Insert suspend fun restoreBudgets(budgets: List<BudgetEntity>)

    @Query("SELECT * FROM categories WHERE id = :id")
    suspend fun category(id: String): CategoryEntity?

    @Query("SELECT EXISTS(SELECT 1 FROM categories WHERE parentId = :id)")
    suspend fun hasSubcategories(id: String): Boolean

    @Query("SELECT EXISTS(SELECT 1 FROM movements WHERE category = :id OR subcategory = :id)")
    suspend fun hasCategoryMovements(id: String): Boolean

    @Query("DELETE FROM categories WHERE id = :id")
    suspend fun deleteCategory(id: String)

    @Query("SELECT * FROM accounts WHERE id = :id")
    suspend fun account(id: Long): AccountEntity?

    @Query("""
        SELECT COALESCE(SUM(
            CASE
                WHEN destinationId = :id THEN receivedMinor
                WHEN type = 'INCOME' THEN amountMinor
                ELSE -amountMinor
            END
        ), 0) FROM movements WHERE (accountId = :id OR destinationId = :id) AND day <= :throughDay
    """)
    suspend fun accountMovementNet(id: Long, throughDay: Long): Long

    @Query("""
        SELECT EXISTS(SELECT 1 FROM movements WHERE accountId = :id AND installments IS NOT NULL)
            OR EXISTS(SELECT 1 FROM recurring_rules WHERE template_accountId = :id AND template_installments IS NOT NULL)
            OR EXISTS(SELECT 1 FROM recurring_pending WHERE template_accountId = :id AND template_installments IS NOT NULL)
            OR EXISTS(SELECT 1 FROM movement_templates WHERE details_accountId = :id AND details_installments IS NOT NULL)
    """)
    suspend fun hasInstallments(id: Long): Boolean

    @Query("SELECT * FROM account_reconciliations ORDER BY day DESC, id DESC")
    fun reconciliations(): Flow<List<AccountReconciliationEntity>>

    @Query("SELECT * FROM account_reconciliations ORDER BY day DESC, id DESC")
    suspend fun backupReconciliations(): List<AccountReconciliationEntity>

    @Query("SELECT * FROM account_reconciliations WHERE accountId = :id ORDER BY day DESC, id DESC LIMIT 1")
    suspend fun latestReconciliation(id: Long): AccountReconciliationEntity?

    @Query("SELECT COALESCE(SUM(statementMinor - recordedMinor), 0) FROM account_reconciliations WHERE accountId = :id AND day <= :throughDay")
    suspend fun reconciliationNet(id: Long, throughDay: Long): Long

    @Insert suspend fun insert(reconciliation: AccountReconciliationEntity)
    @Insert suspend fun restoreReconciliations(reconciliations: List<AccountReconciliationEntity>)

    @Query("SELECT * FROM movements WHERE id = :id")
    suspend fun movement(id: Long): MovementEntity?

    @Query("SELECT * FROM movements WHERE series_ruleId = :ruleId AND series_scheduledDay > :day")
    suspend fun laterMovements(ruleId: Long, day: Long): List<MovementEntity>

    @Query("DELETE FROM movements WHERE series_ruleId = :ruleId AND series_scheduledDay >= :day")
    suspend fun deleteSeriesFrom(ruleId: Long, day: Long)

    @Insert suspend fun insert(movement: MovementEntity)

    @Query("UPDATE accounts SET archived = :archived WHERE id = :id")
    suspend fun archive(id: Long, archived: Boolean)

    @Upsert suspend fun save(category: CategoryEntity)
    @Upsert suspend fun save(account: AccountEntity)
    @Upsert suspend fun save(movement: MovementEntity)
    @Upsert suspend fun save(budget: BudgetEntity)
    @Delete suspend fun delete(movement: MovementEntity)
    @Delete suspend fun delete(budget: BudgetEntity)
}

@Dao
internal interface RecurrenceDao {
    @Query("SELECT * FROM recurring_rules WHERE deleted = 0 ORDER BY template_day, id")
    fun watchRules(): Flow<List<RecurringRuleEntity>>

    @Query("SELECT * FROM recurring_pending ORDER BY template_day, ruleId")
    fun watchPending(): Flow<List<PendingOccurrenceEntity>>

    @Query("SELECT * FROM recurring_rules ORDER BY template_day, id")
    suspend fun rules(): List<RecurringRuleEntity>

    @Query("SELECT * FROM recurring_pending ORDER BY template_day, ruleId")
    suspend fun pending(): List<PendingOccurrenceEntity>

    @Query("""
        SELECT EXISTS(SELECT 1 FROM recurring_rules WHERE template_category = :id OR template_subcategory = :id)
            OR EXISTS(SELECT 1 FROM recurring_pending WHERE template_category = :id OR template_subcategory = :id)
    """)
    suspend fun usesCategory(id: String): Boolean

    @Query("SELECT * FROM recurring_rules WHERE id = :id")
    suspend fun rule(id: Long): RecurringRuleEntity?

    @Query("SELECT * FROM recurring_pending WHERE ruleId = :id AND template_day = :day")
    suspend fun pending(id: Long, day: Long): PendingOccurrenceEntity?

    @Query("SELECT * FROM recurring_rules WHERE deleted = 0 AND (remaining IS NULL OR remaining > 0) AND (endDay IS NULL OR template_day <= endDay) AND ((paused = 0 AND template_day <= :day) OR (paused = 1 AND resumeDay <= :day)) ORDER BY template_day, id")
    suspend fun due(day: Long): List<RecurringRuleEntity>

    @Query("SELECT * FROM recurring_pending WHERE ruleId = :ruleId AND template_day > :day")
    suspend fun laterPending(ruleId: Long, day: Long): List<PendingOccurrenceEntity>

    @Query("DELETE FROM recurring_pending WHERE ruleId = :ruleId AND template_day >= :day")
    suspend fun deletePendingFrom(ruleId: Long, day: Long)

    @Insert suspend fun insert(rule: RecurringRuleEntity): Long
    @Update suspend fun update(rule: RecurringRuleEntity)
    @Insert suspend fun insert(pending: PendingOccurrenceEntity)
    @Update suspend fun update(pending: PendingOccurrenceEntity)
    @Delete suspend fun delete(pending: PendingOccurrenceEntity)

    @Query("DELETE FROM recurring_pending WHERE ruleId = :ruleId")
    suspend fun deletePending(ruleId: Long)

    @Query("DELETE FROM recurring_rules")
    suspend fun clearRules()

    @Insert suspend fun restoreRules(rules: List<RecurringRuleEntity>)
    @Insert suspend fun restorePending(pending: List<PendingOccurrenceEntity>)
}

@Dao
internal interface MovementTemplateDao {
    @Query("SELECT * FROM movement_templates ORDER BY name COLLATE NOCASE, id")
    fun watch(): Flow<List<MovementTemplateEntity>>

    @Query("SELECT * FROM movement_templates ORDER BY name COLLATE NOCASE, id")
    suspend fun all(): List<MovementTemplateEntity>

    @Query("SELECT EXISTS(SELECT 1 FROM movement_templates WHERE id = :id)")
    suspend fun exists(id: Long): Boolean

    @Query("SELECT EXISTS(SELECT 1 FROM movement_templates WHERE details_category = :id OR details_subcategory = :id)")
    suspend fun usesCategory(id: String): Boolean

    @Upsert suspend fun save(template: MovementTemplateEntity)
    @Insert suspend fun restore(templates: List<MovementTemplateEntity>)

    @Query("DELETE FROM movement_templates WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("DELETE FROM movement_templates")
    suspend fun clear()
}
