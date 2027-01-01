package com.saldoclaro.domain.rules

import com.saldoclaro.domain.model.*
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit

internal val cardDays = 1..31

enum class CardPaymentStatus { PAID, DUE, OVERDUE }

/** Estimate of the last closed statement of a card and of what will go into the next one. */
data class CreditCardStatement(
    val closeDay: Long,
    val dueDay: Long,
    val dueMinor: Long,
    val nextCloseDay: Long,
    val unbilledMinor: Long,
    val status: CardPaymentStatus,
)

/** A day that the month does not have falls on its last one. */
private fun YearMonth.clampedDay(day: Int): LocalDate = atDay(minOf(day, lengthOfMonth()))

/** First date on [day] of the month that is on or after [from]. */
private fun nextDate(day: Int, from: LocalDate): LocalDate {
    val month = YearMonth.from(from)
    return month.clampedDay(day).takeIf { it >= from } ?: month.plusMonths(1).clampedDay(day)
}

/** Part of a purchase already included in the statements closed up to [close]. */
private fun Movement.billedMinor(statementDay: Int, close: LocalDate): Long {
    val count = installments ?: 1
    val first = nextDate(statementDay, LocalDate.ofEpochDay(day))
    if (first > close) return 0
    val closed = ChronoUnit.MONTHS.between(YearMonth.from(first), YearMonth.from(close)) + 1
    // The remainder of the division goes in the last installment, so that all of them add up to the purchase.
    return if (closed >= count) amountMinor else amountMinor * closed / count
}

/**
 * Statement of [account] as of [today], or null if it is not a card with both days. It has no interest or bank
 * charges. Purchases made on the closing day belong to that statement, which closes when the day ends.
 * A purchase in installments owes its whole amount from the start, but is billed one part per statement.
 */
fun FinanceSnapshot.creditCardStatement(account: Account, today: LocalDate): CreditCardStatement? {
    val statementDay = account.statementDay
    val paymentDay = account.paymentDay
    if (account.type != AccountType.CREDIT || statementDay == null || paymentDay == null) return null
    val nextClose = nextDate(statementDay, today)
    val close = YearMonth.from(nextClose).minusMonths(1).clampedDay(statementDay)
    val due = nextDate(paymentDay, close.plusDays(1))
    val day = today.toEpochDay()
    val unbilled = movements.filter {
        it.accountId == account.id && it.type != MovementType.INCOME && it.day <= day
    }.sumOf { it.amountMinor - it.billedMinor(statementDay, close) }
    // Taken from the balance, so that payments, refunds, the opening balance and reconciliations all count.
    val debt = (-balanceAt(account, day)).coerceAtLeast(0L)
    val pending = (debt - unbilled).coerceAtLeast(0L)
    val status = when {
        pending == 0L -> CardPaymentStatus.PAID
        today > due -> CardPaymentStatus.OVERDUE
        else -> CardPaymentStatus.DUE
    }
    return CreditCardStatement(close.toEpochDay(), due.toEpochDay(), pending, nextClose.toEpochDay(),
        // Installments paid in advance are no longer owed.
        minOf(unbilled, debt), status)
}
