package com.saldoclaro.domain.model

import java.time.LocalDate
import java.time.YearMonth

data class DateWindow(val start: LocalDate, val endExclusive: LocalDate) {
    val end: LocalDate get() = endExclusive.minusDays(1)
    val totalDays: Long get() = endExclusive.toEpochDay() - start.toEpochDay()

    fun elapsedDays(date: LocalDate): Long =
        (date.toEpochDay() - start.toEpochDay() + 1).coerceIn(0, totalDays)
}

data class MonthCycle(val startDay: Int = 1) {
    init {
        require(startDay in 1..31)
    }

    fun monthContaining(date: LocalDate): YearMonth {
        val month = YearMonth.from(date)
        return if (date < boundary(month)) month.minusMonths(1) else month
    }

    fun window(month: YearMonth): DateWindow = DateWindow(boundary(month), boundary(month.plusMonths(1)))

    private fun boundary(month: YearMonth): LocalDate = month.atDay(minOf(startDay, month.lengthOfMonth()))
}
