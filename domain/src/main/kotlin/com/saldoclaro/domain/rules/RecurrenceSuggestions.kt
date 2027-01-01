package com.saldoclaro.domain.rules

import com.saldoclaro.domain.model.*

import java.text.Normalizer
import java.time.LocalDate
import java.time.YearMonth
import java.util.Locale

data class RecurrenceSuggestion(val template: Movement, val settings: RepeatSettings)

private data class ExpenseKey(val accountId: Long, val category: String?, val subcategory: String?, val note: String)

private val accents = Regex("\\p{M}+")
private val wordSeparators = Regex("[^\\p{L}\\p{N}]+")

private fun Movement.expenseKey(): ExpenseKey? {
    val normalized = Normalizer.normalize(note.lowercase(Locale.ROOT), Normalizer.Form.NFD)
        .replace(accents, "").replace(wordSeparators, " ").trim()
    return normalized.takeIf { it.isNotBlank() }?.let { ExpenseKey(accountId, category, subcategory, it) }
}

fun FinanceSnapshot.recurrenceSuggestions(
    recurrence: RecurringState, currency: CurrencyCode, today: LocalDate,
): List<RecurrenceSuggestion> {
    val end = today.toEpochDay()
    val existing = recurrence.rules.asSequence().filter { !it.deleted && !it.finished && it.template.type == MovementType.EXPENSE }
        .mapNotNull { it.template.expenseKey() }.toSet()
    val candidates = movements.asSequence().filter {
        it.type == MovementType.EXPENSE && it.occurrence == null && it.day in end - 89..end &&
            accountById[it.accountId]?.let { account -> !account.archived && account.currency == currency } == true &&
            categoryById[it.category]?.archived == false && categoryPath(it.subcategory).none(Category::archived)
    }.mapNotNull { movement -> movement.expenseKey()?.takeUnless { it in existing }?.let { it to movement } }
        .groupBy({ it.first }, { it.second })

    return candidates.values.mapNotNull { history ->
        val months = history.groupBy { YearMonth.from(LocalDate.ofEpochDay(it.day)) }
        val latest = months.keys.maxOrNull() ?: return@mapNotNull null
        if (YearMonth.from(today).minusMonths(1) > latest) return@mapNotNull null
        val samples = (0L..2L).map { months[latest.minusMonths(it)]?.singleOrNull() ?: return@mapNotNull null }
        val dates = samples.map { LocalDate.ofEpochDay(it.day) }
        val allMonthEnd = dates.all { it.dayOfMonth == it.lengthOfMonth() }
        val anchor = dates.first().dayOfMonth
        val range = dates.maxOf(LocalDate::getDayOfMonth) - dates.minOf(LocalDate::getDayOfMonth)
        val minAmount = samples.minOf(Movement::amountMinor)
        if ((!allMonthEnd && range > 4) || samples.maxOf(Movement::amountMinor) * 10 > minAmount * 11) return@mapNotNull null
        val monthEnd = if (allMonthEnd) MonthEnd.LAST_DAY else MonthEnd.FIXED_DAY
        val frequency = RepeatFrequency.MONTHLY
        val first = frequency.resume(samples.first().day, anchor, end + 1, monthEnd)
        RecurrenceSuggestion(samples.first(), RepeatSettings(RecurrenceMode.MANUAL, frequency, first, monthEnd = monthEnd))
    }.sortedByDescending { it.template.day }
}
