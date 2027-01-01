package com.saldoclaro.domain.repository

import com.saldoclaro.domain.model.FinanceSnapshot

interface BackupCodec {
    fun encode(data: FinanceSnapshot): String
    fun decode(content: String): FinanceSnapshot
}
