package com.saldoclaro.data.local

import android.content.Context
import androidx.room.Room
import androidx.room.withTransaction
import com.saldoclaro.domain.model.*
import com.saldoclaro.domain.repository.*
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map

fun openFinanceStore(context: Context): FinanceStore = RoomFinanceStore(
    Room.databaseBuilder(context.applicationContext, FinanceDatabase::class.java, "saldo-claro.db")
        .addMigrations(*migrations)
        .build()
)

/** Storage only: every business rule lives in the domain use cases. */
internal class RoomFinanceStore(private val database: FinanceDatabase) : FinanceStore {
    private val dao = database.finance()
    private val recurringDao = database.recurrences()
    private val templateDao = database.movementTemplates()

    override val transactions = object : TransactionRunner {
        override suspend fun <T> inTransaction(block: suspend () -> T): T = database.withTransaction(block)
    }

    override val snapshots = object : FinanceSnapshotRepository {
        override val snapshot = combine(
            dao.accounts(), dao.movements(), dao.budgets(), dao.categories(), dao.reconciliations(),
        ) { accounts, movements, budgets, categories, reconciliations ->
            FinanceSnapshot(
                accounts.map(AccountEntity::toDomain), movements.map(MovementEntity::toDomain),
                budgets.map(BudgetEntity::toDomain), categories.map(CategoryEntity::toDomain),
                reconciliations = reconciliations.map(AccountReconciliationEntity::toDomain),
            )
        }.combine(templateDao.watch()) { data, saved ->
            data.copy(movementTemplates = saved.map(MovementTemplateEntity::toDomain))
        }

        override suspend fun load(): FinanceSnapshot = database.withTransaction {
            FinanceSnapshot(
                dao.backupAccounts().map(AccountEntity::toDomain),
                dao.backupMovements().map(MovementEntity::toDomain),
                dao.backupBudgets().map(BudgetEntity::toDomain),
                dao.backupCategories().map(CategoryEntity::toDomain),
                RecurringState(recurringDao.rules().map(RecurringRuleEntity::toDomain),
                    recurringDao.pending().map(PendingOccurrenceEntity::toDomain)),
                dao.backupReconciliations().map(AccountReconciliationEntity::toDomain),
                templateDao.all().map(MovementTemplateEntity::toDomain),
            )
        }

        override suspend fun replaceAll(snapshot: FinanceSnapshot) = database.withTransaction {
            templateDao.clear()
            recurringDao.clearRules()
            dao.clearMovements()
            dao.clearBudgets()
            dao.clearAccounts()
            dao.clearCategories()
            dao.restoreAccounts(snapshot.accounts.map(Account::toEntity))
            dao.restoreReconciliations(snapshot.reconciliations.map(AccountReconciliation::toEntity))
            dao.restoreCategories(snapshot.categories.map(Category::toEntity))
            dao.restoreMovements(snapshot.movements.map(Movement::toEntity))
            dao.restoreBudgets(snapshot.budgets.map(Budget::toEntity))
            recurringDao.restoreRules(snapshot.recurrence.rules.map(RecurringRule::toEntity))
            recurringDao.restorePending(snapshot.recurrence.pending.map(PendingOccurrence::toEntity))
            templateDao.restore(snapshot.movementTemplates.map(MovementTemplate::toEntity))
        }
    }

    override val accounts = object : AccountRepository {
        override suspend fun find(id: Long) = dao.account(id)?.toDomain()
        override suspend fun save(account: Account) = dao.save(account.toEntity())
        override suspend fun setArchived(id: Long, archived: Boolean) = dao.archive(id, archived)
        override suspend fun movementNet(id: Long, throughDay: Long) = dao.accountMovementNet(id, throughDay)
        override suspend fun reconciliationNet(id: Long, throughDay: Long) = dao.reconciliationNet(id, throughDay)
        override suspend fun latestReconciliation(id: Long) = dao.latestReconciliation(id)?.toDomain()
        override suspend fun addReconciliation(reconciliation: AccountReconciliation) =
            dao.insert(reconciliation.toEntity())
        override suspend fun hasInstallments(id: Long) = dao.hasInstallments(id)
    }

    override val movements = object : MovementRepository {
        override suspend fun find(id: Long) = dao.movement(id)?.toDomain()
        override suspend fun insert(movement: Movement) = dao.insert(movement.toEntity())
        override suspend fun save(movement: Movement) = dao.save(movement.toEntity())
        override suspend fun delete(movement: Movement) = dao.delete(movement.toEntity())
        override suspend fun seriesAfter(ruleId: Long, day: Long) =
            dao.laterMovements(ruleId, day).map(MovementEntity::toDomain)
        override suspend fun deleteSeriesFrom(ruleId: Long, day: Long) = dao.deleteSeriesFrom(ruleId, day)
    }

    override val categories = object : CategoryRepository {
        override suspend fun find(id: String) = dao.category(id)?.toDomain()
        override suspend fun all() = dao.backupCategories().map(CategoryEntity::toDomain)
        override suspend fun save(category: Category) = dao.save(category.toEntity())
        override suspend fun delete(id: String) = dao.deleteCategory(id)
        override suspend fun hasChildren(id: String) = dao.hasSubcategories(id)
        override suspend fun hasMovements(id: String) = dao.hasCategoryMovements(id)
    }

    override val budgets = object : BudgetRepository {
        override suspend fun all() = dao.backupBudgets().map(BudgetEntity::toDomain)
        override suspend fun save(budget: Budget) = dao.save(budget.toEntity())
        override suspend fun delete(budget: Budget) = dao.delete(budget.toEntity())
    }

    override val recurrences = object : RecurrenceRepository {
        override val state = combine(
            recurringDao.watchRules().map { rules -> rules.map(RecurringRuleEntity::toDomain) },
            recurringDao.watchPending().map { pending -> pending.map(PendingOccurrenceEntity::toDomain) },
            ::RecurringState,
        )
        override suspend fun findRule(id: Long) = recurringDao.rule(id)?.toDomain()
        override suspend fun dueRules(day: Long) = recurringDao.due(day).map(RecurringRuleEntity::toDomain)
        override suspend fun insertRule(rule: RecurringRule) = recurringDao.insert(rule.toEntity())
        override suspend fun updateRule(rule: RecurringRule) = recurringDao.update(rule.toEntity())
        override suspend fun findPending(ruleId: Long, day: Long) = recurringDao.pending(ruleId, day)?.toDomain()
        override suspend fun pendingAfter(ruleId: Long, day: Long) =
            recurringDao.laterPending(ruleId, day).map(PendingOccurrenceEntity::toDomain)
        override suspend fun insertPending(pending: PendingOccurrence) = recurringDao.insert(pending.toEntity())
        override suspend fun updatePending(pending: PendingOccurrence) = recurringDao.update(pending.toEntity())
        override suspend fun deletePending(pending: PendingOccurrence) = recurringDao.delete(pending.toEntity())
        override suspend fun deletePendingFrom(ruleId: Long, day: Long) = recurringDao.deletePendingFrom(ruleId, day)
        override suspend fun deleteAllPending(ruleId: Long) = recurringDao.deletePending(ruleId)
        override suspend fun usesCategory(id: String) = recurringDao.usesCategory(id)
    }

    override val templates = object : MovementTemplateRepository {
        override suspend fun exists(id: Long) = templateDao.exists(id)
        override suspend fun save(template: MovementTemplate) = templateDao.save(template.toEntity())
        override suspend fun delete(id: Long) = templateDao.delete(id)
        override suspend fun usesCategory(id: String) = templateDao.usesCategory(id)
    }
}
