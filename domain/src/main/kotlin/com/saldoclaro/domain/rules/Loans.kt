package com.saldoclaro.domain.rules

import com.saldoclaro.domain.model.*
import java.time.LocalDate

/** Both sides of the loans in one currency. They are never netted against each other. */
data class LoanTotals(val owedToMeMinor: Long = 0, val iOweMinor: Long = 0)

fun FinanceSnapshot.loanTotals(today: LocalDate): Map<CurrencyCode, LoanTotals> =
    accounts.filter { it.isLoan && !it.archived }.groupBy(Account::currency).mapValues { (_, loans) ->
        val balances = loans.map { balanceAt(it, today.toEpochDay()) }
        LoanTotals(balances.filter { it > 0L }.sum(), -balances.filter { it < 0L }.sum())
    }

/** The account a new movement starts with: a loan only when there is nothing else. */
fun FinanceSnapshot.defaultMovementAccount(): Account? {
    val active = accounts.filterNot(Account::archived)
    return active.firstOrNull { !it.isLoan } ?: active.firstOrNull()
}

/**
 * Unsaved transfer for the editor. With [lent] the money goes into the loan (lending or paying back); otherwise it comes
 * out of it. The other side is left empty when there is no active account in the currency of the loan.
 */
fun FinanceSnapshot.loanTransfer(loan: Account, lent: Boolean, day: Long, minute: Int?): Movement {
    val other = accounts.firstOrNull { !it.archived && !it.isLoan && it.currency == loan.currency }?.id
    return Movement(
        type = MovementType.TRANSFER, amountMinor = 0L, day = day, minuteOfDay = minute,
        // 0 is no account: the editor asks for one.
        accountId = if (lent) other ?: 0L else loan.id,
        destinationId = if (lent) loan.id else other,
    )
}
