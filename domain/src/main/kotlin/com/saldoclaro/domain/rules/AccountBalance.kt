package com.saldoclaro.domain.rules

import com.saldoclaro.domain.model.*

fun openingForCurrentBalance(currentBalance: Long, movementNet: Long): Long {
    requireRule(currentBalance in -MAX_MINOR..MAX_MINOR, FinanceRule.CURRENT_BALANCE)
    val result = try {
        Math.subtractExact(currentBalance, movementNet)
    } catch (_: ArithmeticException) {
        throw FinanceRuleException(FinanceRule.OPENING_BALANCE_RANGE)
    }
    requireRule(result in -MAX_MINOR..MAX_MINOR, FinanceRule.OPENING_BALANCE_RANGE)
    return result
}

fun Account.availableCredit(balance: Long): Long = creditLimitMinor + balance
