package com.saldoclaro.domain.model

enum class AccountType(val label: String) { BANK("Banco"), CASH("Efectivo"), CREDIT("Tarjeta"), SAVINGS("Ahorros"), LOAN("Préstamo") }

data class Account(
    val id: Long = 0,
    val name: String,
    val type: AccountType,
    val currency: CurrencyCode,
    val openingMinor: Long,
    val archived: Boolean = false,
    val creditLimitMinor: Long = 0,
    val details: String = "",
    val icon: IconGlyph? = null,
    val iconColor: IconBackground? = null,
    /** Savings target in minor units; 0 means that the account has none. Credit accounts never have one. */
    val goalMinor: Long = 0,
    val goalDay: Long? = null,
    /** Days of the month on which a credit card closes its statement and must be paid: both or neither. */
    val statementDay: Int? = null,
    val paymentDay: Int? = null,
)

/** A loan with one person: a positive balance is owed to the user and a negative one is owed by the user. */
val Account.isLoan: Boolean get() = type == AccountType.LOAN

data class AccountReconciliation(
    val id: Long = 0,
    val accountId: Long,
    val day: Long,
    val recordedMinor: Long,
    val statementMinor: Long,
) {
    val adjustmentMinor: Long get() = statementMinor - recordedMinor
}

enum class ReconciliationResult { SAVED, BALANCE_CHANGED }

val AccountType.defaultIcon: CategoryIcon
    get() = when (this) {
        AccountType.BANK -> CategoryIcon.BANK
        AccountType.CASH -> CategoryIcon.CASH
        AccountType.CREDIT -> CategoryIcon.CARD
        AccountType.SAVINGS -> CategoryIcon.SAVINGS
        AccountType.LOAN -> CategoryIcon.FAMILY
    }
