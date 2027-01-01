package com.saldoclaro.domain.rules

import com.saldoclaro.domain.model.*

import java.time.LocalDate

enum class PaceStatus { ON_TRACK, CAUTION, FAST }

data class BudgetPace(val elapsedShare: Float, val status: PaceStatus)

fun Budget.pace(window: BudgetWindow, date: LocalDate, spentMinor: Long): BudgetPace? {
    if (date < window.start || date >= window.endExclusive || limitMinor <= 0) return null
    val elapsed = window.elapsedDays(date)
    val timeShare = elapsed.toDouble() / window.totalDays
    val spentShare = spentMinor.toDouble() / limitMinor
    val status = when {
        spentShare <= timeShare -> PaceStatus.ON_TRACK
        spentShare - timeShare <= 0.15 + 1e-12 -> PaceStatus.CAUTION
        else -> PaceStatus.FAST
    }
    return BudgetPace(timeShare.toFloat(), status)
}
