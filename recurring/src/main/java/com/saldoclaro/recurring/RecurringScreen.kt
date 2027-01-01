package com.saldoclaro.recurring

import com.saldoclaro.ui.R as Strings
import com.saldoclaro.ui.uiStrings
import com.saldoclaro.ui.label
import com.saldoclaro.ui.repeatInterval
import com.saldoclaro.ui.movementTitle
import com.saldoclaro.ui.transferDestinationName

import androidx.compose.foundation.layout.*
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.unit.dp
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import com.saldoclaro.domain.model.*
import com.saldoclaro.ui.AmountRow
import com.saldoclaro.ui.DeleteDialog
import com.saldoclaro.ui.DateSelectDialog
import com.saldoclaro.ui.Page
import com.saldoclaro.ui.ActionMenu
import com.saldoclaro.ui.AddAction
import com.saldoclaro.ui.ActionMenuItem
import com.saldoclaro.ui.Panel
import com.saldoclaro.ui.money
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
fun RecurringScreen(
    data: FinanceSnapshot,
    state: RecurringState,
    onBack: () -> Unit,
    onAdd: () -> Unit,
    onEdit: (RecurringRule) -> Unit,
    onDeleteRule: (RecurringRule) -> Unit,
    onPause: (RecurringRule, Boolean, Long?) -> Unit,
    onSkip: (RecurringRule) -> Unit,
    onReview: (PendingOccurrence) -> Unit,
    onDiscard: (PendingOccurrence) -> Unit,
    onRemindLater: (PendingOccurrence) -> Unit,
    enableNotifications: (() -> Unit)?,
) {
    val text = uiStrings()
    var skipId by rememberSaveable { mutableStateOf<Long?>(null) }
    var skipDay by rememberSaveable { mutableStateOf<Long?>(null) }
    var deleteId by rememberSaveable { mutableStateOf<Long?>(null) }
    var pauseId by rememberSaveable { mutableStateOf<Long?>(null) }
    var choosingResumeDate by rememberSaveable { mutableStateOf(false) }
    Page(text(Strings.string.copy_movimientos_recurrentes), onBack = onBack,
        actions = { AddAction(text(Strings.string.new_recurring_movement), onClick = onAdd) }
    ) {
        if (state.rules.isEmpty()) Panel { Text(text(Strings.string.repeat_empty)) }
        if (enableNotifications != null && state.rules.isNotEmpty()) {
            TextButton(onClick = enableNotifications) { Text(text(Strings.string.repeat_enable_notifications)) }
        }
        PendingTransactions(data, state.pending, onReview, onDiscard, onRemindLater)
        if (state.rules.isNotEmpty()) Text(text(Strings.string.repeat_rules), style = MaterialTheme.typography.titleLarge)
        state.rules.forEach { rule ->
            Panel {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) { TemplateSummary(data, rule.template, rule.variableAmount) }
                    ActionMenu(text(Strings.string.recurring_options)) { close ->
                        if (!rule.finished) {
                            ActionMenuItem(text(Strings.string.repeat_edit_rule), close) { onEdit(rule) }
                            ActionMenuItem(text(if (rule.paused) Strings.string.copy_reanudar else Strings.string.copy_pausar), close) {
                                if (rule.paused) onPause(rule, false, null) else pauseId = rule.id
                            }
                            if (!rule.paused) ActionMenuItem(text(Strings.string.copy_saltar_proxima), close) {
                                skipId = rule.id
                                skipDay = rule.template.day
                            }
                        }
                        ActionMenuItem(text(Strings.string.repeat_delete_rule), close) { deleteId = rule.id }
                    }
                }
                val schedule = listOfNotNull(text.repeatInterval(rule.frequency, rule.interval),
                    rule.monthEnd.takeUnless { it == MonthEnd.FIXED_DAY }?.let(text::label), text.label(rule.mode)
                ).joinToString(" · ")
                val resumeDay = rule.resumeDay
                val status = when {
                    rule.finished -> text(Strings.string.repeat_finished)
                    resumeDay != null -> text(Strings.string.repeat_paused_until, dateLabel(resumeDay, text.locale))
                    rule.paused -> text(Strings.string.paused_mode, schedule)
                    else -> {
                        val minute = rule.template.minuteOfDay ?: DEFAULT_RECURRENCE_MINUTE
                        val time = LocalTime.ofSecondOfDay(minute * 60L)
                            .format(DateTimeFormatter.ofLocalizedTime(java.time.format.FormatStyle.SHORT).withLocale(text.locale))
                        text(Strings.string.next_occurrence, "${dateLabel(rule.template.day, text.locale)} · $time", schedule)
                    }
                }
                Text(status, style = MaterialTheme.typography.bodySmall)
                rule.endDay?.let { Text(text(Strings.string.repeat_end_summary, dateLabel(it, text.locale)),
                    style = MaterialTheme.typography.bodySmall) }
                rule.remaining?.takeIf { it > 0 }?.let { Text(text(Strings.string.repeat_count, it)) }

            }
        }
    }

    state.rules.find { it.id == pauseId }?.let { rule ->
        val close = {
            pauseId = null
            choosingResumeDate = false
        }
        if (choosingResumeDate) {
            val earliest = today() + 1
            DateSelectDialog(earliest, close, text(Strings.string.repeat_pause_until), earliestDay = earliest) { resumeDay ->
                onPause(rule, true, resumeDay)
                close()
            }
        } else {
            AlertDialog(
                onDismissRequest = close,
                title = { Text(text(Strings.string.copy_pausar)) },
                text = {
                    Column {
                        TextButton(onClick = { choosingResumeDate = true }) {
                            Text(text(Strings.string.repeat_pause_until))
                        }
                        TextButton(onClick = {
                            onPause(rule, true, null)
                            close()
                        }) { Text(text(Strings.string.repeat_pause_indefinite)) }
                    }
                },
                confirmButton = { TextButton(onClick = close) { Text(text(Strings.string.copy_cancelar)) } }
            )
        }
    }

    state.rules.find { it.id == deleteId }?.let { rule ->
        AlertDialog(
            onDismissRequest = { deleteId = null },
            title = { Text(text(Strings.string.repeat_delete_rule)) },
            text = { Text(text(Strings.string.repeat_delete_details)) },
            dismissButton = { TextButton(onClick = { deleteId = null }) { Text(text(Strings.string.copy_cancelar)) } },
            confirmButton = {
                TextButton(onClick = {
                    onDeleteRule(rule)
                    deleteId = null
                }) { Text(text(Strings.string.copy_eliminar), color = MaterialTheme.colorScheme.error) }
            }
        )
    }

    state.rules.find { it.id == skipId && it.template.day == skipDay }?.let { rule ->
        DeleteDialog(text(Strings.string.skip_occurrence_date, dateLabel(rule.template.day, text.locale)), onClose = {
            skipId = null; skipDay = null
        }, confirmLabel = text(Strings.string.copy_saltar)) {
            onSkip(rule)
            skipId = null; skipDay = null
        }
    }
}

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun PendingTransactions(
    data: FinanceSnapshot,
    pending: List<PendingOccurrence>,
    onReview: (PendingOccurrence) -> Unit,
    onDiscard: (PendingOccurrence) -> Unit,
    onRemindLater: (PendingOccurrence) -> Unit,
    onSeeAll: (() -> Unit)? = null,
) {
    if (pending.isEmpty()) return
    val text = uiStrings()
    val day = today()
    var discardId by rememberSaveable { mutableStateOf<Long?>(null) }
    var discardDay by rememberSaveable { mutableStateOf<Long?>(null) }

    Panel {
        Text(text(Strings.string.copy_pendientes_de_confirmacion), style = MaterialTheme.typography.titleLarge)
        val visible = if (onSeeAll == null) pending else
            pending.sortedBy { (it.reminderDay ?: it.template.day) > day }.take(3)
        visible.forEach { occurrence ->
            key(occurrence.ruleId, occurrence.template.day) {
                TemplateSummary(data, occurrence.template, occurrence.variableAmount)
                Text(text(Strings.string.scheduled_date, dateLabel(occurrence.template.day, text.locale)),
                    style = MaterialTheme.typography.bodySmall)
                val reminder = occurrence.reminderDay
                if (reminder != null && reminder > day) {
                    Text(text(Strings.string.repeat_reminder_date, dateLabel(reminder, text.locale)),
                        style = MaterialTheme.typography.bodySmall)
                }
                FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    TextButton(onClick = { onReview(occurrence) }) { Text(text(Strings.string.copy_revisar_y_confirmar)) }
                    TextButton(onClick = {
                        discardId = occurrence.ruleId
                        discardDay = occurrence.template.day
                    }) { Text(text(Strings.string.repeat_skip_once)) }
                    if (reminder == null || reminder <= day) {
                        TextButton(onClick = { onRemindLater(occurrence) }) { Text(text(Strings.string.repeat_snooze)) }
                    }
                }
            }
        }
        if (onSeeAll != null) TextButton(onClick = onSeeAll) { Text(text(Strings.string.repeat_review_all)) }
    }
    pending.find { it.ruleId == discardId && it.template.day == discardDay }?.let { occurrence ->
        DeleteDialog(text(Strings.string.copy_saltar_este_movimiento_pendiente), onClose = {
            discardId = null
            discardDay = null
        }, confirmLabel = text(Strings.string.repeat_skip_once)) {
            onDiscard(occurrence)
            discardId = null
            discardDay = null
        }
    }
}

@Composable
private fun TemplateSummary(data: FinanceSnapshot, movement: Movement, variable: Boolean) {
    val text = uiStrings()
    val account = data.accountById[movement.accountId]
    val destination = text.transferDestinationName(data, movement)
    val title = movement.note.ifBlank { text.movementTitle(data, movement) }
    if (account == null) Text(title, style = MaterialTheme.typography.titleMedium)
    else {
        AmountRow(title, if (variable) text(Strings.string.repeat_variable_amount) else money(movement.amountMinor, account.currency))
        val accounts = if (destination == null) account.name else "${account.name} → $destination"
        Text("${text.label(movement.type)} · $accounts", color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodySmall)
    }
}

private fun dateLabel(day: Long, locale: Locale): String =
    LocalDate.ofEpochDay(day).format(DateTimeFormatter.ofPattern("d MMM yyyy", locale))
