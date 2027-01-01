package com.saldoclaro.domain.usecase

import com.saldoclaro.domain.model.*
import com.saldoclaro.domain.repository.*
import kotlin.coroutines.CoroutineContext
import kotlin.coroutines.coroutineContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

internal object UnusedBackupCodec : BackupCodec {
    override fun encode(data: FinanceSnapshot): String = error("Not used")
    override fun decode(content: String): FinanceSnapshot = error("Not used")
}

/** Reproduces the ordering, filters, keys and cascades of the Room queries. */
internal class FakeFinanceStore : FinanceStore {
    private data class State(
        val accounts: Map<Long, Account> = emptyMap(),
        val movements: Map<Long, Movement> = emptyMap(),
        val budgets: Map<Long, Budget> = emptyMap(),
        val categories: Map<String, Category> = emptyMap(),
        val rules: Map<Long, RecurringRule> = emptyMap(),
        val pending: Map<Pair<Long, Long>, PendingOccurrence> = emptyMap(),
        val reconciliations: Map<Long, AccountReconciliation> = emptyMap(),
        val templates: Map<Long, MovementTemplate> = emptyMap(),
        val lastIds: Map<String, Long> = emptyMap(),
    )

    private val state = MutableStateFlow(State())
    var failMovementInsert = false

    /** AUTOINCREMENT: ids are never reused, and explicit ids move the sequence forward. */
    private fun assignId(table: String, id: Long): Long {
        val last = state.value.lastIds[table] ?: 0L
        val assigned = if (id == 0L) last + 1 else id
        state.value = state.value.copy(lastIds = state.value.lastIds + (table to maxOf(last, assigned)))
        return assigned
    }

    private val State.sortedAccounts get() = accounts.values.sortedWith(compareBy(Account::archived, Account::id))
    private val State.sortedMovements get() = movements.values.sortedWith(
        compareByDescending(Movement::day).thenByDescending { it.minuteOfDay ?: -1 }.thenByDescending(Movement::id))
    private val State.sortedBudgets get() = budgets.values.sortedBy(Budget::id)
    private val State.sortedCategories get() = categories.values.sortedWith(
        compareBy<Category> { it.archived }.thenBy(String.CASE_INSENSITIVE_ORDER) { it.name })
    private val State.sortedRules get() = rules.values.sortedWith(compareBy({ it.template.day }, { it.id }))
    private val State.sortedPending get() = pending.values.sortedWith(compareBy({ it.template.day }, { it.ruleId }))
    private val State.sortedReconciliations get() = reconciliations.values.sortedWith(
        compareByDescending(AccountReconciliation::day).thenByDescending(AccountReconciliation::id))
    private val State.sortedTemplates get() = templates.values.sortedWith(
        compareBy<MovementTemplate, String>(String.CASE_INSENSITIVE_ORDER) { it.name }.thenBy { it.id })

    private class Transaction(val owner: FakeFinanceStore) : CoroutineContext.Element {
        override val key: CoroutineContext.Key<*> get() = Key
        companion object Key : CoroutineContext.Key<Transaction>
    }

    override val transactions = object : TransactionRunner {
        private val mutex = Mutex()

        override suspend fun <T> inTransaction(block: suspend () -> T): T {
            if (coroutineContext[Transaction]?.owner === this@FakeFinanceStore) return block()
            return mutex.withLock {
                val before = state.value
                try {
                    withContext(Transaction(this@FakeFinanceStore)) { block() }
                } catch (failure: Throwable) {
                    state.value = before
                    throw failure
                }
            }
        }
    }

    override val snapshots = object : FinanceSnapshotRepository {
        override val snapshot = state.map {
            FinanceSnapshot(it.sortedAccounts, it.sortedMovements, it.sortedBudgets, it.sortedCategories,
                reconciliations = it.sortedReconciliations, movementTemplates = it.sortedTemplates)
        }

        override suspend fun load(): FinanceSnapshot = state.value.let {
            FinanceSnapshot(it.sortedAccounts, it.sortedMovements, it.sortedBudgets, it.sortedCategories,
                RecurringState(it.sortedRules, it.sortedPending), it.sortedReconciliations, it.sortedTemplates)
        }

        override suspend fun replaceAll(snapshot: FinanceSnapshot) {
            state.value = State(lastIds = state.value.lastIds)
            snapshot.accounts.forEach { accounts.save(it) }
            snapshot.reconciliations.forEach { accounts.addReconciliation(it) }
            snapshot.categories.forEach { categories.save(it) }
            snapshot.movements.forEach { movements.insert(it) }
            snapshot.budgets.forEach { budgets.save(it) }
            snapshot.recurrence.rules.forEach { recurrences.insertRule(it) }
            snapshot.recurrence.pending.forEach { recurrences.insertPending(it) }
            snapshot.movementTemplates.forEach { templates.save(it) }
        }
    }

    override val accounts = object : AccountRepository {
        override suspend fun find(id: Long) = state.value.accounts[id]
        override suspend fun save(account: Account) {
            val id = assignId("accounts", account.id)
            state.value = state.value.copy(accounts = state.value.accounts + (id to account.copy(id = id)))
        }
        override suspend fun setArchived(id: Long, archived: Boolean) {
            state.value.accounts[id]?.let { save(it.copy(archived = archived)) }
        }
        override suspend fun movementNet(id: Long, throughDay: Long) = state.value.movements.values
            .filter { (it.accountId == id || it.destinationId == id) && it.day <= throughDay }
            .sumOf {
                when {
                    it.destinationId == id -> it.receivedMinor ?: 0L
                    it.type == MovementType.INCOME -> it.amountMinor
                    else -> -it.amountMinor
                }
            }
        override suspend fun reconciliationNet(id: Long, throughDay: Long) = state.value.reconciliations.values
            .filter { it.accountId == id && it.day <= throughDay }.sumOf { it.statementMinor - it.recordedMinor }
        override suspend fun hasInstallments(id: Long) = state.value.let { data ->
            (data.movements.values + data.rules.values.map { it.template } + data.pending.values.map { it.template } +
                data.templates.values.map { it.movement }).any { it.accountId == id && it.installments != null }
        }
        override suspend fun latestReconciliation(id: Long) =
            state.value.sortedReconciliations.firstOrNull { it.accountId == id }
        override suspend fun addReconciliation(reconciliation: AccountReconciliation) {
            check(reconciliation.accountId in state.value.accounts) { "FOREIGN KEY" }
            val id = assignId("account_reconciliations", reconciliation.id)
            check(id !in state.value.reconciliations) { "PRIMARY KEY" }
            state.value = state.value.copy(reconciliations = state.value.reconciliations + (id to reconciliation.copy(id = id)))
        }
    }

    override val movements = object : MovementRepository {
        override suspend fun find(id: Long) = state.value.movements[id]
        override suspend fun insert(movement: Movement) {
            check(!failMovementInsert) { "Forced failure" }
            check(movement.id !in state.value.movements) { "PRIMARY KEY" }
            save(movement)
        }
        override suspend fun save(movement: Movement) {
            val id = assignId("movements", movement.id)
            check(movement.occurrence == null || state.value.movements.values.none {
                it.id != id && it.occurrence == movement.occurrence
            }) { "UNIQUE series" }
            state.value = state.value.copy(movements = state.value.movements + (id to movement.copy(id = id)))
        }
        override suspend fun delete(movement: Movement) {
            state.value = state.value.copy(movements = state.value.movements - movement.id)
        }
        override suspend fun seriesAfter(ruleId: Long, day: Long) = state.value.movements.values
            .filter { it.occurrence?.let { o -> o.ruleId == ruleId && o.scheduledDay > day } == true }
        override suspend fun deleteSeriesFrom(ruleId: Long, day: Long) {
            state.value = state.value.copy(movements = state.value.movements.filterValues {
                it.occurrence?.let { o -> o.ruleId == ruleId && o.scheduledDay >= day } != true
            })
        }
    }

    override val categories = object : CategoryRepository {
        override suspend fun find(id: String) = state.value.categories[id]
        override suspend fun all() = state.value.sortedCategories
        override suspend fun save(category: Category) {
            state.value = state.value.copy(categories = state.value.categories + (category.id to category))
        }
        override suspend fun delete(id: String) {
            state.value = state.value.copy(categories = state.value.categories - id)
        }
        override suspend fun hasChildren(id: String) = state.value.categories.values.any { it.parentId == id }
        override suspend fun hasMovements(id: String) =
            state.value.movements.values.any { it.category == id || it.subcategory == id }
    }

    override val budgets = object : BudgetRepository {
        override suspend fun all() = state.value.sortedBudgets
        override suspend fun save(budget: Budget) {
            val id = assignId("budgets", budget.id)
            state.value = state.value.copy(budgets = state.value.budgets + (id to budget.copy(id = id)))
        }
        override suspend fun delete(budget: Budget) {
            state.value = state.value.copy(budgets = state.value.budgets - budget.id)
        }
    }

    override val recurrences = object : RecurrenceRepository {
        override val state = this@FakeFinanceStore.state.map {
            RecurringState(it.sortedRules.filterNot(RecurringRule::deleted), it.sortedPending)
        }
        private var data: State
            get() = this@FakeFinanceStore.state.value
            set(value) { this@FakeFinanceStore.state.value = value }

        override suspend fun findRule(id: Long) = data.rules[id]
        override suspend fun dueRules(day: Long) = data.sortedRules.filter { rule ->
            !rule.deleted && (rule.remaining == null || rule.remaining!! > 0) &&
                (rule.endDay == null || rule.template.day <= rule.endDay!!) &&
                (!rule.paused && rule.template.day <= day || rule.paused && rule.resumeDay?.let { it <= day } == true)
        }
        override suspend fun insertRule(rule: RecurringRule): Long {
            val id = assignId("recurring_rules", rule.id)
            check(id !in data.rules) { "PRIMARY KEY" }
            data = data.copy(rules = data.rules + (id to rule.copy(id = id)))
            return id
        }
        override suspend fun updateRule(rule: RecurringRule) {
            if (rule.id in data.rules) data = data.copy(rules = data.rules + (rule.id to rule))
        }
        override suspend fun findPending(ruleId: Long, day: Long) = data.pending[ruleId to day]
        override suspend fun pendingAfter(ruleId: Long, day: Long) =
            data.pending.values.filter { it.ruleId == ruleId && it.template.day > day }
        override suspend fun insertPending(pending: PendingOccurrence) {
            check(pending.ruleId in data.rules) { "FOREIGN KEY" }
            val key = pending.ruleId to pending.template.day
            check(key !in data.pending) { "PRIMARY KEY" }
            data = data.copy(pending = data.pending + (key to pending))
        }
        override suspend fun updatePending(pending: PendingOccurrence) {
            val key = pending.ruleId to pending.template.day
            if (key in data.pending) data = data.copy(pending = data.pending + (key to pending))
        }
        override suspend fun deletePending(pending: PendingOccurrence) {
            data = data.copy(pending = data.pending - (pending.ruleId to pending.template.day))
        }
        override suspend fun deletePendingFrom(ruleId: Long, day: Long) {
            data = data.copy(pending = data.pending.filterValues { it.ruleId != ruleId || it.template.day < day })
        }
        override suspend fun deleteAllPending(ruleId: Long) {
            data = data.copy(pending = data.pending.filterValues { it.ruleId != ruleId })
        }
        override suspend fun usesCategory(id: String) =
            (data.rules.values.map { it.template } + data.pending.values.map { it.template })
                .any { it.category == id || it.subcategory == id }
    }

    override val templates = object : MovementTemplateRepository {
        override suspend fun exists(id: Long) = id in state.value.templates
        override suspend fun save(template: MovementTemplate) {
            val id = assignId("movement_templates", template.id)
            state.value = state.value.copy(templates = state.value.templates + (id to template.copy(id = id)))
        }
        override suspend fun delete(id: Long) {
            state.value = state.value.copy(templates = state.value.templates - id)
        }
        override suspend fun usesCategory(id: String) =
            state.value.templates.values.any { it.movement.category == id || it.movement.subcategory == id }
    }
}
