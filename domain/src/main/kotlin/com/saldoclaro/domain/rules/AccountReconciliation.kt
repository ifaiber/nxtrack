package com.saldoclaro.domain.rules

import com.saldoclaro.domain.model.MAX_MINOR
import java.time.LocalDate

fun reconciliationDifference(recordedMinor: Long, statementMinor: Long): Long? {
    if (statementMinor !in -MAX_MINOR..MAX_MINOR ||
        recordedMinor !in (statementMinor - 2 * MAX_MINOR)..(statementMinor + 2 * MAX_MINOR)
    ) return null
    return statementMinor - recordedMinor
}

internal val firstReconciliationDay = LocalDate.of(1, 1, 1).toEpochDay()
