package com.saldoclaro.domain.usecase

import com.saldoclaro.domain.model.FinanceSnapshot
import com.saldoclaro.domain.repository.BackupCodec
import com.saldoclaro.domain.repository.FinanceStore
import com.saldoclaro.domain.rules.validateBackup

class BackupUseCases internal constructor(
    private val store: FinanceStore,
    private val codec: BackupCodec,
) {
    suspend fun snapshot(): FinanceSnapshot = store.snapshots.load()

    fun encode(data: FinanceSnapshot): String = codec.encode(data)

    fun decode(content: String): FinanceSnapshot = codec.decode(content)

    suspend fun restore(data: FinanceSnapshot): Unit = store.transactions.inTransaction {
        data.validateBackup()
        store.snapshots.replaceAll(data)
    }
}
