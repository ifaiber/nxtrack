package com.saldoclaro.domain.rules

import com.saldoclaro.domain.model.*
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/** Days a goal date may take; backups cannot read years outside 1..9999. */
internal val goalDays = LocalDate.of(1, 1, 1).toEpochDay()..LocalDate.of(9999, 12, 31).toEpochDay()

data class SavingsGoalProgress(
    val goalMinor: Long,
    val savedMinor: Long,
    val remainingMinor: Long,
    /** From 0 to 1, even when the goal is exceeded. */
    val ratio: Float,
    val day: Long?,
    val reached: Boolean,
    val overdue: Boolean,
    /** Suggested contribution; null without a date, after it or once the goal is reached. */
    val monthlyMinor: Long?,
)

/** Progress of [account] towards its goal with the [balance] it has [today], or null without a goal. */
fun savingsGoal(account: Account, balance: Long, today: LocalDate): SavingsGoalProgress? {
    val goal = account.goalMinor
    if (goal <= 0L || account.type == AccountType.CREDIT || account.isLoan) return null
    val saved = balance.coerceAtLeast(0L)
    val remaining = (goal - saved).coerceAtLeast(0L)
    val reached = remaining == 0L
    val date = account.goalDay?.let(LocalDate::ofEpochDay)
    val overdue = !reached && date != null && date < today
    val monthly = if (reached || overdue || date == null) null else {
        // Whole months until the date, rounded up: the current month always counts.
        val whole = ChronoUnit.MONTHS.between(today, date)
        val months = (if (today.plusMonths(whole) < date) whole + 1 else whole).coerceAtLeast(1L)
        (remaining + months - 1) / months
    }
    return SavingsGoalProgress(goal, saved, remaining, (saved.toDouble() / goal).coerceAtMost(1.0).toFloat(),
        account.goalDay, reached, overdue, monthly)
}
