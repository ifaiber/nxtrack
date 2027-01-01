package com.saldoclaro.domain.usecase

import com.saldoclaro.domain.model.*
import com.saldoclaro.domain.repository.FinanceStore
import com.saldoclaro.domain.rules.MovementEdits
import java.time.LocalDate
import java.time.ZonedDateTime

class RecurrenceUseCases internal constructor(
    private val store: FinanceStore,
    private val validator: MovementValidator,
    private val today: () -> Long,
) {
    private val rules = store.recurrences
    private val movements = store.movements

    suspend fun schedule(movement: Movement, settings: RepeatSettings) {
        store.transactions.inTransaction {
            val earliest = today()
            requireRule(settings.firstDay != null && settings.firstDay >= earliest, FinanceRule.TODAY_OR_FUTURE)
            create(movement, settings, earliest)
        }
    }

    // Called inside the transaction that creates the rule and, for fixed amounts, its first movement.
    internal suspend fun create(
        movement: Movement,
        settings: RepeatSettings,
        earliest: Long = movement.day + if (settings.variableAmount) 0 else 1,
    ): SeriesOccurrence {
        val firstDay = settings.firstDay
        requireRule(firstDay == null || firstDay >= earliest, FinanceRule.FIRST_REPEAT_AFTER_MOVEMENT)
        require(settings.remaining == null || settings.remaining > 0)
        validateSettings(settings)
        val anchor = LocalDate.ofEpochDay(firstDay ?: movement.day).dayOfMonth
        val start = when {
            firstDay != null || settings.monthEnd != MonthEnd.FIXED_DAY || settings.variableAmount ->
                settings.firstOccurrence(earliest, anchor)
            else -> settings.frequency.next(movement.day, anchor, interval = settings.interval)
        }
        require(settings.endDay == null || settings.endDay >= start)
        val template = validator.validateTemplate(movement.copy(id = 0, day = start, occurrence = null), settings.variableAmount)
        val id = rules.insertRule(RecurringRule(
            template = template, anchorDay = anchor, mode = settings.mode,
            frequency = settings.frequency, remaining = settings.remaining,
            variableAmount = settings.variableAmount, monthEnd = settings.monthEnd,
            interval = settings.interval, endDay = settings.endDay
        ))
        return SeriesOccurrence(id, movement.day)
    }

    private fun validateSettings(settings: RepeatSettings) {
        require(settings.interval in 1..MAX_REPEAT_INTERVAL)
        require(settings.endDay == null || settings.remaining == null)
        require(!settings.variableAmount || settings.mode == RecurrenceMode.MANUAL)
        require(settings.monthEnd == MonthEnd.FIXED_DAY || settings.frequency == RepeatFrequency.MONTHLY)
    }

    suspend fun processDue(now: ZonedDateTime = ZonedDateTime.now()) = store.transactions.inTransaction {
        rules.dueRules(now.toLocalDate().toEpochDay()).forEach { rule ->
            var occurrence = rule.resumeDay?.let { rule.resumed(it) } ?: rule
            val automatic = if (rule.mode == RecurrenceMode.AUTOMATIC && !rule.variableAmount) {
                try { validator.validate(rule.template) } catch (_: IllegalArgumentException) { null }
            } else null
            while (!occurrence.finished && occurrence.template.isDueAt(now)) {
                val scheduledDay = occurrence.template.day
                if (automatic != null) {
                    movements.insert(automatic.copy(day = scheduledDay, occurrence = SeriesOccurrence(rule.id, scheduledDay)))
                } else {
                    rules.insertPending(PendingOccurrence(rule.id, occurrence.template, variableAmount = rule.variableAmount))
                }
                occurrence = occurrence.advance()
            }
            if (occurrence != rule) rules.updateRule(occurrence)
        }
    }

    suspend fun update(id: Long, movement: Movement, settings: RepeatSettings) = store.transactions.inTransaction {
        val rule = requireRuleNotNull(rules.findRule(id)?.takeUnless(RecurringRule::deleted), FinanceRule.MISSING_RULE)
        val day = settings.firstDay ?: rule.template.day
        requireRule(day >= rule.template.day, FinanceRule.DATE_BEFORE_NEXT)
        require(settings.remaining == null || settings.remaining >= 0)
        val anchor = if (day == rule.template.day) rule.anchorDay else LocalDate.ofEpochDay(day).dayOfMonth
        validateSettings(settings)
        val scheduled = settings.firstOccurrence(day, anchor)
        require(settings.endDay == null || settings.endDay >= scheduled)
        val updated = validator.validateTemplate(movement.copy(id = 0, day = scheduled, occurrence = null), settings.variableAmount)
        rules.updateRule(rule.copy(template = updated, anchorDay = anchor, mode = settings.mode,
            frequency = settings.frequency, remaining = settings.remaining,
            variableAmount = settings.variableAmount, monthEnd = settings.monthEnd,
            interval = settings.interval, endDay = settings.endDay))
    }

    suspend fun pause(id: Long, paused: Boolean, today: Long, resumeDay: Long? = null) = store.transactions.inTransaction {
        val rule = requireRuleNotNull(rules.findRule(id)?.takeUnless(RecurringRule::deleted), FinanceRule.MISSING_RULE)
        require(resumeDay == null || paused && resumeDay > today)
        if (!rule.finished && (rule.paused != paused || rule.resumeDay != resumeDay)) {
            rules.updateRule(if (paused) rule.copy(paused = true, resumeDay = resumeDay) else rule.resumed(today))
        }
    }

    suspend fun skip(id: Long, scheduledDay: Long) = store.transactions.inTransaction {
        val rule = requireRuleNotNull(rules.findRule(id)?.takeUnless(RecurringRule::deleted), FinanceRule.MISSING_RULE)
        requireRule(!rule.paused && !rule.finished && rule.template.day == scheduledDay, FinanceRule.NEXT_DATE_CHANGED)
        rules.updateRule(rule.advance())
    }

    // The movement use case owns the transaction that includes the selected movement.
    internal suspend fun editFrom(occurrence: SeriesOccurrence, edits: MovementEdits) {
        val rule = requireNotNull(rules.findRule(occurrence.ruleId))
        val updatedTemplate = edits.applyTo(rule.template)
        if (!rule.finished && updatedTemplate != rule.template) {
            rules.updateRule(rule.copy(template = validator.validateTemplate(updatedTemplate, rule.variableAmount)))
        }
        rules.pendingAfter(occurrence.ruleId, occurrence.scheduledDay).forEach { pending ->
            val updated = edits.applyTo(pending.template)
            if (updated != pending.template) {
                rules.updatePending(pending.copy(template = validator.validateTemplate(updated, pending.variableAmount)))
            }
        }
        movements.seriesAfter(occurrence.ruleId, occurrence.scheduledDay).forEach { movement ->
            val updated = edits.applyTo(movement)
            if (updated != movement) movements.save(validator.validate(updated))
        }
    }

    internal suspend fun stopFrom(occurrence: SeriesOccurrence) {
        val rule = requireNotNull(rules.findRule(occurrence.ruleId))
        rules.updateRule(rule.copy(remaining = 0, resumeDay = null))
        rules.deletePendingFrom(occurrence.ruleId, occurrence.scheduledDay)
        movements.deleteSeriesFrom(occurrence.ruleId, occurrence.scheduledDay)
    }

    suspend fun delete(id: Long) = store.transactions.inTransaction {
        val rule = rules.findRule(id) ?: return@inTransaction
        if (!rule.deleted) {
            // Keep the series identity for movements already recorded and for their backups.
            // Its installments would otherwise keep the card from changing type with nothing left to remove.
            rules.updateRule(rule.copy(template = rule.template.copy(installments = null),
                remaining = 0, deleted = true, resumeDay = null))
            rules.deleteAllPending(id)
        }
    }

    suspend fun remindLater(id: Long, day: Long, today: Long) = store.transactions.inTransaction {
        val pending = rules.findPending(id, day) ?: return@inTransaction
        rules.updatePending(pending.copy(reminderDay = today + 3))
    }

    suspend fun resolve(id: Long, day: Long, movement: Movement? = null) = store.transactions.inTransaction {
        val pending = requireRuleNotNull(rules.findPending(id, day), FinanceRule.ALREADY_PROCESSED)
        if (movement != null) {
            movements.insert(validator.validate(movement.copy(id = 0, occurrence = SeriesOccurrence(id, day))))
        }
        rules.deletePending(pending)
    }
}
