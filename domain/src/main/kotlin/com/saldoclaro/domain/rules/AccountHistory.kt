package com.saldoclaro.domain.rules

import com.saldoclaro.domain.model.*

data class AccountBalancePoint(val day: Long, val minor: Long)

class AccountHistory internal constructor(
    private val openingMinor: Long,
    private val dailyDeltas: Map<Long, Long>,
    val movements: List<Movement>,
) {
    val firstDay: Long? get() = dailyDeltas.keys.firstOrNull()

    /** First point is the opening balance for the window, followed by end-of-day balances. */
    fun balances(firstDay: Long, lastDay: Long): List<AccountBalancePoint> {
        require(firstDay <= lastDay)
        var balance = openingMinor
        val points = mutableListOf<AccountBalancePoint>()
        for ((day, delta) in dailyDeltas) {
            if (day > lastDay) break
            if (day >= firstDay && points.isEmpty()) {
                points.add(AccountBalancePoint(firstDay - 1, balance))
            }
            balance += delta
            if (day >= firstDay) points.add(AccountBalancePoint(day, balance))
        }
        if (points.isEmpty()) points.add(AccountBalancePoint(firstDay - 1, balance))
        if (points.last().day < lastDay) points.add(AccountBalancePoint(lastDay, balance))
        return points
    }
}

fun FinanceSnapshot.accountHistory(account: Account, throughDay: Long): AccountHistory {
    val dailyDeltas = sortedMapOf<Long, Long>()
    val accountMovements = movements.filter { movement ->
        movement.day <= throughDay && (movement.accountId == account.id || movement.destinationId == account.id)
    }.sortedWith(compareByDescending(Movement::day).thenByDescending { it.minuteOfDay }.thenByDescending(Movement::id))

    accountMovements.forEach { movement ->
        movement.forEachAccountDelta { accountId, delta ->
            if (accountId == account.id) dailyDeltas.merge(movement.day, delta, Long::plus)
        }
    }
    reconciliationsByAccount[account.id].orEmpty().forEach { reconciliation ->
        if (reconciliation.day <= throughDay) {
            dailyDeltas.merge(reconciliation.day, reconciliation.adjustmentMinor, Long::plus)
        }
    }
    return AccountHistory(account.openingMinor, dailyDeltas, accountMovements)
}
