package com.saldoclaro.domain.usecase

import com.saldoclaro.domain.model.FinanceSnapshot
import com.saldoclaro.domain.model.RecurringState
import com.saldoclaro.domain.model.today
import com.saldoclaro.domain.repository.BackupCodec
import com.saldoclaro.domain.repository.FinanceStore
import kotlinx.coroutines.flow.Flow

/** Entry point to every finance operation: reads plus the write rules grouped by aggregate. */
class FinanceUseCases(
    private val store: FinanceStore,
    codec: BackupCodec,
    today: () -> Long = ::today,
) {
    private val validator = MovementValidator(store)

    /** Does not include recurrence; observe [recurrence] for that. */
    val snapshot: Flow<FinanceSnapshot> get() = store.snapshots.snapshot
    val recurrence: Flow<RecurringState> get() = store.recurrences.state

    suspend fun loadSnapshot(): FinanceSnapshot = store.snapshots.load()

    val accounts = AccountUseCases(store, today)
    val recurrences = RecurrenceUseCases(store, validator, today)
    val movements = MovementUseCases(store, validator, recurrences)
    val categories = CategoryUseCases(store)
    val budgets = BudgetUseCases(store)
    val templates = TemplateUseCases(store, validator)
    val backups = BackupUseCases(store, codec)
}
