package com.saldoclaro.domain.rules

import com.saldoclaro.domain.model.*

import java.time.LocalDate

data class LiquidityShortage(val day: Long, val missingMinor: Long, val scheduledDay: Long = day)

data class AccountProjection(
    val currentMinor: Long,
    val closingMinor: Long,
    val shortage: LiquidityShortage?,
    val hasUnknownAmounts: Boolean,
    val history: List<Long>,
    val forecast: List<Long>,
)

data class LiquidityProjection(
    val closingDay: LocalDate,
    val byAccount: Map<Long, AccountProjection>,
    val closingByCurrency: Map<CurrencyCode, Long>,
)

private data class ProjectedDelta(val day: Long, val scheduledDay: Long, val minute: Int, val amount: Long)

fun FinanceSnapshot.liquidityProjection(
    recurrence: RecurringState,
    cycle: MonthCycle,
    today: LocalDate,
    includeHistory: Boolean = true,
): LiquidityProjection {
    val day = today.toEpochDay()
    val horizon = day + 30
    val historyStart = if (includeHistory) day - 30 else day
    val window = cycle.window(cycle.monthContaining(today))
    val close = window.end.toEpochDay()
    val actualBalances = mutableMapOf<Long, Long>()
    val actualByAccount = mutableMapOf<Long, MutableMap<Long, Long>>()
    val projected = mutableMapOf<Long, MutableList<ProjectedDelta>>()
    val unknown = mutableSetOf<Long>()

    fun addProjected(movement: Movement, date: Long) {
        movement.forEachAccountDelta { id, delta ->
            // Unknown times are ordered conservatively around timed movements.
            val minute = movement.minuteOfDay ?: if (delta < 0) -1 else 1440
            projected.getOrPut(id, ::mutableListOf).add(ProjectedDelta(date, movement.day, minute, delta))
        }
    }

    fun addActual(id: Long, date: Long, delta: Long) {
        if (date < historyStart) {
            actualBalances[id] = actualBalances.getOrDefault(id, 0L) + delta
        } else {
            val days = actualByAccount.getOrPut(id, ::mutableMapOf)
            days[date] = days.getOrDefault(date, 0L) + delta
        }
    }

    for (movement in movements) {
        when {
            movement.day <= day -> movement.forEachAccountDelta { id, delta -> addActual(id, movement.day, delta) }
            movement.day <= horizon -> addProjected(movement, movement.day)
        }
    }
    reconciliations.forEach {
        if (it.day <= day && it.adjustmentMinor != 0L) addActual(it.accountId, it.day, it.adjustmentMinor)
    }
    for (occurrence in scheduledOccurrences(recurrence, window.start.toEpochDay(), horizon + 1)) {
        val movement = occurrence.template
        if (accountById[movement.accountId]?.archived != false ||
            (movement.destinationId != null && accountById[movement.destinationId]?.archived != false)
        ) continue
        if (occurrence.variableAmount) {
            if (movement.day <= close) {
                unknown.add(movement.accountId)
                movement.destinationId?.let(unknown::add)
            }
        } else {
            addProjected(movement, maxOf(day, movement.day))
        }
    }

    val active = accounts.filterNot(Account::archived)
    val byAccount = active.associate { account ->
        var balance = account.openingMinor + actualBalances.getOrDefault(account.id, 0L)
        val history = (historyStart..day).map { date ->
            balance += actualByAccount[account.id]?.get(date) ?: 0L
            balance
        }
        val current = balance
        var closing = current
        var firstShortage: LiquidityShortage? = null
        val hasKnownLimit = account.type != AccountType.CREDIT || account.creditLimitMinor > 0
        val deltas = projected[account.id].orEmpty().sortedWith(
            compareBy(ProjectedDelta::day, ProjectedDelta::minute, ProjectedDelta::amount)
        ).iterator()
        var next = if (deltas.hasNext()) deltas.next() else null
        val forecast = (day..horizon).map { date ->
            while (next?.day == date) {
                val entry = checkNotNull(next)
                val delta = entry.amount
                balance += delta
                val available = if (account.type == AccountType.CREDIT) account.availableCredit(balance) else balance
                if (hasKnownLimit && !account.isLoan && date < day + 7 && firstShortage == null && delta < 0 && available < 0) {
                    firstShortage = LiquidityShortage(date, -available, entry.scheduledDay)
                }
                next = if (deltas.hasNext()) deltas.next() else null
            }
            if (date == close) closing = balance
            balance
        }
        account.id to AccountProjection(current, closing, firstShortage, account.id in unknown, history, forecast)
    }
    // A loan is not available money: it is projected on its own and never raises a shortage.
    val totals = active.filterNot(Account::isLoan).groupBy(Account::currency).mapValues { (_, items) ->
        items.sumOf { byAccount.getValue(it.id).closingMinor }
    }
    return LiquidityProjection(window.end, byAccount, totals)
}
