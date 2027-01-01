package com.saldoclaro.domain.usecase

import com.saldoclaro.domain.model.*
import com.saldoclaro.domain.repository.FinanceStore
import com.saldoclaro.domain.rules.cardDays
import com.saldoclaro.domain.rules.firstReconciliationDay
import com.saldoclaro.domain.rules.goalDays
import com.saldoclaro.domain.rules.openingForCurrentBalance
import com.saldoclaro.domain.rules.reconciliationDifference

class AccountUseCases internal constructor(
    private val store: FinanceStore,
    private val today: () -> Long,
) {
    private val accounts = store.accounts

    suspend fun save(account: Account, currentBalance: Long? = null) = store.transactions.inTransaction {
        val name = account.name.trim()
        requireRule(name.isNotEmpty() && name.length <= 50, FinanceRule.NAME_LENGTH)
        requireRule(account.creditLimitMinor in 0..MAX_MINOR, FinanceRule.CREDIT_LIMIT)
        requireRule(account.details.length <= 500, FinanceRule.DETAILS_LENGTH)
        val previous = if (account.id == 0L) null else requireRuleNotNull(accounts.find(account.id), FinanceRule.MISSING_ACCOUNT)
        requireRule(previous == null || previous.currency == account.currency, FinanceRule.KEEP_CURRENCY)
        requireRule(previous == null || previous.isLoan == account.isLoan, FinanceRule.KEEP_LOAN_TYPE)
        requireRule(previous?.type != AccountType.CREDIT || account.type == AccountType.CREDIT ||
            !accounts.hasInstallments(previous.id), FinanceRule.ACCOUNT_HAS_INSTALLMENTS)
        val opening = if (currentBalance == null) {
            previous?.openingMinor ?: account.openingMinor
        } else {
            val net = previous?.let { accountNet(it.id, today()) } ?: 0L
            openingForCurrentBalance(currentBalance, net)
        }
        requireRule(opening in -MAX_MINOR..MAX_MINOR, FinanceRule.OPENING_BALANCE_RANGE)
        requireRule(account.goalMinor in 0..MAX_MINOR, FinanceRule.SAVINGS_GOAL)
        val hasGoal = account.goalMinor > 0 && account.type != AccountType.CREDIT && !account.isLoan
        val goalDay = account.goalDay.takeIf { hasGoal }
        // A date that was already stored may be in the past; a new one may not.
        requireRule(goalDay == null || goalDay == previous?.goalDay ||
            goalDay >= today() && goalDay in goalDays, FinanceRule.SAVINGS_GOAL)
        val credit = account.type == AccountType.CREDIT
        val statementDay = account.statementDay.takeIf { credit }
        val paymentDay = account.paymentDay.takeIf { credit }
        requireRule((statementDay == null) == (paymentDay == null) &&
            listOfNotNull(statementDay, paymentDay).all { it in cardDays }, FinanceRule.CARD_DATES)
        accounts.save(account.copy(name = name, openingMinor = opening,
            statementDay = statementDay, paymentDay = paymentDay,
            goalMinor = if (hasGoal) account.goalMinor else 0, goalDay = goalDay,
            creditLimitMinor = if (credit) account.creditLimitMinor else 0,
            details = account.details.trim(), archived = previous?.archived ?: account.archived))
    }

    private suspend fun accountNet(id: Long, day: Long): Long =
        accounts.movementNet(id, day) + accounts.reconciliationNet(id, day)

    suspend fun reconcile(
        accountId: Long, day: Long, statementMinor: Long, expectedBalanceMinor: Long, applyAdjustment: Boolean,
    ): ReconciliationResult = store.transactions.inTransaction {
        val account = requireRuleNotNull(accounts.find(accountId), FinanceRule.MISSING_ACCOUNT)
        requireRule(!account.archived, FinanceRule.ARCHIVED_ACCOUNT)
        val latest = accounts.latestReconciliation(accountId)
        requireRule(day in (latest?.day ?: firstReconciliationDay)..today(), FinanceRule.RECONCILIATION_DATE)
        val recorded = account.openingMinor + accountNet(accountId, day)
        requireRule(reconciliationDifference(recorded, statementMinor) != null, FinanceRule.RECONCILIATION_AMOUNT)
        if (latest?.day == day && latest.statementMinor == statementMinor && recorded == statementMinor) {
            return@inTransaction ReconciliationResult.SAVED
        }
        if (recorded != expectedBalanceMinor) return@inTransaction ReconciliationResult.BALANCE_CHANGED
        requireRule(recorded == statementMinor || applyAdjustment, FinanceRule.CONFIRM_ADJUSTMENT)
        accounts.addReconciliation(AccountReconciliation(accountId = accountId, day = day,
            recordedMinor = recorded, statementMinor = statementMinor))
        ReconciliationResult.SAVED
    }

    suspend fun setArchived(id: Long, archived: Boolean) {
        accounts.setArchived(id, archived)
    }
}
