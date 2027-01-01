package com.saldoclaro.domain.model

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.YearMonth
import java.time.temporal.ChronoUnit

enum class RecurrenceMode(val label: String) {
    AUTOMATIC("Automático"), MANUAL("Confirmación manual")
}

data class RepeatSettings(
    val mode: RecurrenceMode,
    val frequency: RepeatFrequency = RepeatFrequency.MONTHLY,
    val firstDay: Long? = null,
    val remaining: Int? = null,
    val variableAmount: Boolean = false,
    val monthEnd: MonthEnd = MonthEnd.FIXED_DAY,
    val interval: Int = 1,
    val endDay: Long? = null,
) {
    fun firstOccurrence(earliestDay: Long, anchorDay: Int): Long {
        val reference = firstDay ?: earliestDay
        return when {
            frequency == RepeatFrequency.BUSINESS_DAYS -> LocalDate.ofEpochDay(reference).onWeekday().toEpochDay()
            monthEnd == MonthEnd.FIXED_DAY -> reference
            else -> frequency.resume(reference, anchorDay, reference, monthEnd)
        }
    }
}

enum class MonthEnd {
    FIXED_DAY, LAST_DAY, LAST_WEEKDAY;

    internal fun date(month: YearMonth, anchor: Int): LocalDate {
        if (this == FIXED_DAY) return month.atDay(minOf(anchor, month.lengthOfMonth()))
        val last = month.atEndOfMonth()
        if (this == LAST_DAY) return last
        return when (last.dayOfWeek) {
            DayOfWeek.SATURDAY -> last.minusDays(1)
            DayOfWeek.SUNDAY -> last.minusDays(2)
            else -> last
        }
    }
}

enum class RepeatFrequency {
    DAILY, WEEKLY, EVERY_TWO_WEEKS, MONTHLY, YEARLY, BUSINESS_DAYS;

    fun next(day: Long, anchorDay: Int, monthEnd: MonthEnd = MonthEnd.FIXED_DAY, interval: Int = 1): Long {
        val date = LocalDate.ofEpochDay(day)
        val weekday = date.dayOfWeek.value
        val origin = if (this == BUSINESS_DAYS && weekday > 5) date.minusDays(weekday - 5L) else date
        return dateAt(origin, anchorDay, monthEnd, interval.toLong()).toEpochDay()
    }

    internal fun resume(
        day: Long, anchorDay: Int, today: Long, monthEnd: MonthEnd = MonthEnd.FIXED_DAY, interval: Int = 1,
    ): Long {
        val origin = LocalDate.ofEpochDay(day)
        val target = LocalDate.ofEpochDay(maxOf(day, today))
        if (origin == target && monthEnd == MonthEnd.FIXED_DAY && this != BUSINESS_DAYS) return day
        val days = target.toEpochDay() - day
        val units = when (this) {
            DAILY -> days
            WEEKLY -> days / 7
            EVERY_TWO_WEEKS -> days / 14
            BUSINESS_DAYS -> {
                val weekday = origin.onWeekday()
                val elapsed = (target.toEpochDay() - weekday.toEpochDay()).coerceAtLeast(0)
                elapsed / 7 * 5 + (0L until elapsed % 7).count { weekday.plusDays(it).dayOfWeek.value <= 5 }
            }
            MONTHLY -> ChronoUnit.MONTHS.between(YearMonth.from(origin), YearMonth.from(target))
            YEARLY -> (target.year - origin.year).toLong()
        }
        val index = units / interval
        val candidate = if (index == 0L && monthEnd == MonthEnd.FIXED_DAY && this != BUSINESS_DAYS) origin
            else dateAt(origin, anchorDay, monthEnd, index * interval)
        return (if (candidate >= target) candidate else dateAt(origin, anchorDay, monthEnd, (index + 1) * interval)).toEpochDay()
    }

    private fun dateAt(date: LocalDate, anchor: Int, monthEnd: MonthEnd, units: Long): LocalDate = when (this) {
        DAILY -> date.plusDays(units)
        WEEKLY -> date.plusWeeks(units)
        EVERY_TWO_WEEKS -> date.plusWeeks(units * 2)
        BUSINESS_DAYS -> {
            val start = date.onWeekday()
            val weekday = start.dayOfWeek.value - 1
            start.plusDays(units + 2 * ((weekday + units) / 5))
        }
        MONTHLY -> monthEnd.date(YearMonth.from(date).plusMonths(units), anchor)
        YEARLY -> MonthEnd.FIXED_DAY.date(YearMonth.from(date).plusYears(units), anchor)
    }
}

private fun LocalDate.onWeekday(): LocalDate =
    if (dayOfWeek.value <= 5) this else plusDays(8L - dayOfWeek.value)

const val MAX_REPEAT_INTERVAL = 999
const val DEFAULT_RECURRENCE_MINUTE = 9 * 60

fun recurrenceTime(day: Long, minuteOfDay: Int?, zone: ZoneId): ZonedDateTime =
    LocalDate.ofEpochDay(day).atTime(LocalTime.ofSecondOfDay((minuteOfDay ?: DEFAULT_RECURRENCE_MINUTE) * 60L))
        .atZone(zone)

internal fun Movement.isDueAt(now: ZonedDateTime): Boolean =
    !recurrenceTime(day, minuteOfDay, now.zone).isAfter(now)

data class RecurringRule(
    val id: Long = 0L,
    val template: Movement,
    val anchorDay: Int,
    val mode: RecurrenceMode,
    val paused: Boolean = false,
    val frequency: RepeatFrequency = RepeatFrequency.MONTHLY,
    val remaining: Int? = null,
    val deleted: Boolean = false,
    val variableAmount: Boolean = false,
    val monthEnd: MonthEnd = MonthEnd.FIXED_DAY,
    val resumeDay: Long? = null,
    val interval: Int = 1,
    val endDay: Long? = null,
) {
    val settings: RepeatSettings get() = RepeatSettings(mode, frequency, template.day, remaining, variableAmount, monthEnd, interval, endDay)

    val finished: Boolean get() = remaining == 0 || endDay?.let { template.day > it } == true

    internal fun resumed(day: Long): RecurringRule = copy(
        template = template.copy(day = frequency.resume(template.day, anchorDay, day, monthEnd, interval)),
        paused = false,
        resumeDay = null,
    )

    internal fun advance(): RecurringRule = copy(
        template = template.copy(day = frequency.next(template.day, anchorDay, monthEnd, interval)),
        remaining = remaining?.minus(1),
    )
}

data class PendingOccurrence(
    val ruleId: Long,
    val template: Movement,
    val reminderDay: Long? = null,
    val variableAmount: Boolean = false,
)

data class RecurringState(
    val rules: List<RecurringRule> = emptyList(),
    val pending: List<PendingOccurrence> = emptyList(),
)
