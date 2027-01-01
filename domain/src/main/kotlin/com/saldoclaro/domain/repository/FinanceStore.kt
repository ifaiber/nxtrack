package com.saldoclaro.domain.repository

import com.saldoclaro.domain.model.*
import kotlinx.coroutines.flow.Flow

/** Reentrant: a nested call joins the outer transaction. A thrown exception rolls everything back. */
interface TransactionRunner {
    suspend fun <T> inTransaction(block: suspend () -> T): T
}

interface FinanceSnapshotRepository {
    /** Does not include recurrence, which is observed separately through [RecurrenceRepository.state]. */
    val snapshot: Flow<FinanceSnapshot>

    /** Complete atomic read, including deleted recurrence rules. */
    suspend fun load(): FinanceSnapshot
    suspend fun replaceAll(snapshot: FinanceSnapshot)
}

interface AccountRepository {
    suspend fun find(id: Long): Account?
    suspend fun save(account: Account)
    suspend fun setArchived(id: Long, archived: Boolean)
    suspend fun movementNet(id: Long, throughDay: Long): Long
    suspend fun reconciliationNet(id: Long, throughDay: Long): Long
    suspend fun latestReconciliation(id: Long): AccountReconciliation?
    suspend fun addReconciliation(reconciliation: AccountReconciliation)

    /** Whether a movement, rule (even a deleted one), pending occurrence or template of [id] uses installments. */
    suspend fun hasInstallments(id: Long): Boolean
}

interface MovementRepository {
    suspend fun find(id: Long): Movement?
    suspend fun insert(movement: Movement)
    suspend fun save(movement: Movement)
    suspend fun delete(movement: Movement)
    suspend fun seriesAfter(ruleId: Long, day: Long): List<Movement>
    suspend fun deleteSeriesFrom(ruleId: Long, day: Long)
}

interface CategoryRepository {
    suspend fun find(id: String): Category?
    suspend fun all(): List<Category>
    suspend fun save(category: Category)
    suspend fun delete(id: String)
    suspend fun hasChildren(id: String): Boolean
    suspend fun hasMovements(id: String): Boolean
}

interface BudgetRepository {
    suspend fun all(): List<Budget>
    suspend fun save(budget: Budget)
    suspend fun delete(budget: Budget)
}

interface RecurrenceRepository {
    /** Active rules and pending occurrences. */
    val state: Flow<RecurringState>
    suspend fun findRule(id: Long): RecurringRule?
    suspend fun dueRules(day: Long): List<RecurringRule>
    suspend fun insertRule(rule: RecurringRule): Long
    suspend fun updateRule(rule: RecurringRule)
    suspend fun findPending(ruleId: Long, day: Long): PendingOccurrence?
    suspend fun pendingAfter(ruleId: Long, day: Long): List<PendingOccurrence>
    suspend fun insertPending(pending: PendingOccurrence)
    suspend fun updatePending(pending: PendingOccurrence)
    suspend fun deletePending(pending: PendingOccurrence)
    suspend fun deletePendingFrom(ruleId: Long, day: Long)
    suspend fun deleteAllPending(ruleId: Long)
    suspend fun usesCategory(id: String): Boolean
}

interface MovementTemplateRepository {
    suspend fun exists(id: Long): Boolean
    suspend fun save(template: MovementTemplate)
    suspend fun delete(id: Long)
    suspend fun usesCategory(id: String): Boolean
}

interface FinanceStore {
    val transactions: TransactionRunner
    val snapshots: FinanceSnapshotRepository
    val accounts: AccountRepository
    val movements: MovementRepository
    val categories: CategoryRepository
    val budgets: BudgetRepository
    val recurrences: RecurrenceRepository
    val templates: MovementTemplateRepository
}
