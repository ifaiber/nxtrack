package com.saldoclaro.core

fun openingForCurrentBalance(currentBalance: Long, movementNet: Long): Long {
    require(currentBalance in -MAX_MINOR..MAX_MINOR) { "Revisa el saldo actual." }
    val result = try {
        Math.subtractExact(currentBalance, movementNet)
    } catch (_: ArithmeticException) {
        throw IllegalArgumentException("El ajuste excede el rango permitido para el saldo inicial.")
    }
    require(result in -MAX_MINOR..MAX_MINOR) { "El ajuste excede el rango permitido para el saldo inicial." }
    return result
}

fun Account.availableCredit(balance: Long): Long = creditLimitMinor + balance
