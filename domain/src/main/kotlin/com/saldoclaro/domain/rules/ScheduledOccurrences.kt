package com.saldoclaro.domain.rules

import com.saldoclaro.domain.model.*

internal fun FinanceSnapshot.scheduledOccurrences(
    recurrence: RecurringState,
    start: Long,
    endExclusive: Long,
    matches: (Movement) -> Boolean = { true },
): Sequence<PendingOccurrence> = sequence {
    // The original occurrence date remains stable even when a posted transaction is moved.
    val seen = movements.mapNotNullTo(mutableSetOf(), Movement::occurrence)
    for (pending in recurrence.pending) {
        if (pending.template.day in start until endExclusive &&
            seen.add(SeriesOccurrence(pending.ruleId, pending.template.day)) && matches(pending.template)
        ) yield(pending)
    }

    for (rule in recurrence.rules) {
        if (rule.deleted || rule.finished || !matches(rule.template)) continue
        var next = if (rule.paused) rule.resumeDay?.let(rule::resumed) ?: continue else rule
        if (next.remaining == null && next.template.day < start) next = next.resumed(start)
        while (next.template.day < endExclusive && !next.finished) {
            val day = next.template.day
            if (day >= start && seen.add(SeriesOccurrence(next.id, day))) {
                yield(PendingOccurrence(next.id, next.template, variableAmount = next.variableAmount))
            }
            next = next.advance()
        }
    }
}
