package com.saldoclaro.core

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey
import androidx.room.TypeConverter
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit

enum class BudgetUnit(val label: String) {
    DAY("Días"), WEEK("Semanas"), MONTH("Meses"), YEAR("Años")
}

@Entity(tableName = "budgets")
data class Budget(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val currency: CurrencyCode,
    val limitMinor: Long,
    val accountIds: Set<String> = emptySet(),
    val categoryIds: Set<String> = emptySet(),
    val startDay: Long? = null,
    val interval: Int = 1,
    val unit: BudgetUnit = BudgetUnit.MONTH,
    @ColumnInfo(defaultValue = "''") val directCategoryIds: Set<String> = emptySet(),
) {
    val coversAllExpenses: Boolean get() = categoryIds.isEmpty() && directCategoryIds.isEmpty()
    val selectedCategoryIds: Set<String> get() = categoryIds + directCategoryIds
}

class BudgetConverters {
    @TypeConverter fun toStorage(ids: Set<String>): String = ids.sorted().joinToString(",")
    @TypeConverter fun fromStorage(value: String): Set<String> =
        if (value.isEmpty()) emptySet() else value.split(',').toSet()
}

typealias BudgetWindow = DateWindow

fun Budget.window(reference: LocalDate, offset: Int = 0, cycle: MonthCycle = MonthCycle()): BudgetWindow {
    if (startDay == null) return cycle.window(cycle.monthContaining(reference).plusMonths(offset.toLong()))
    val anchor = LocalDate.ofEpochDay(startDay)
    fun boundary(index: Long): LocalDate {
        val steps = index * interval
        return when (unit) {
            BudgetUnit.DAY -> anchor.plusDays(steps)
            BudgetUnit.WEEK -> anchor.plusWeeks(steps)
            BudgetUnit.MONTH -> anchor.plusMonths(steps)
            BudgetUnit.YEAR -> anchor.plusYears(steps)
        }
    }
    val steps = when (unit) {
        BudgetUnit.DAY -> ChronoUnit.DAYS.between(anchor, reference)
        BudgetUnit.WEEK -> ChronoUnit.WEEKS.between(anchor, reference)
        BudgetUnit.MONTH -> ChronoUnit.MONTHS.between(YearMonth.from(anchor), YearMonth.from(reference))
        BudgetUnit.YEAR -> (reference.year - anchor.year).toLong()
    }
    val estimate = (steps / interval).coerceAtLeast(0)
    val current = if (estimate > 0 && boundary(estimate) > reference) estimate - 1 else estimate
    val index = (current + offset).coerceAtLeast(0)
    return BudgetWindow(boundary(index), boundary(index + 1))
}

fun Budget.referenceInMonth(month: YearMonth, today: LocalDate, cycle: MonthCycle): LocalDate =
    if (startDay == null) cycle.window(month).start else minOf(month.atEndOfMonth(), today)

fun FinanceSnapshot.budgetExpenses(budget: Budget, window: BudgetWindow): List<Movement> {
    val start = window.start.toEpochDay()
    val end = window.endExclusive.toEpochDay()
    return movements.filter { it.day >= start && it.day < end && matchesBudgetExpense(budget, it) }
}

private fun FinanceSnapshot.matchesBudgetExpense(budget: Budget, movement: Movement): Boolean =
    movement.type == MovementType.EXPENSE &&
        accountById[movement.accountId]?.currency == budget.currency &&
        (budget.accountIds.isEmpty() || movement.accountId.toString() in budget.accountIds) &&
        (budget.coversAllExpenses || (movement.subcategory ?: movement.category) in budget.directCategoryIds ||
            movement.category in budget.categoryIds ||
            categoryPath(movement.subcategory).any { it.id in budget.categoryIds })

data class BudgetProgress(
    val expenses: List<Movement>,
    val spentToDateMinor: Long,
    val pace: BudgetPace?,
    val dailyAvailability: DailyBudgetAvailability?,
)

fun FinanceSnapshot.budgetProgress(
    budget: Budget,
    window: BudgetWindow,
    today: LocalDate,
    recurrence: RecurringState?,
    smartFeatures: Set<SmartFeature>,
): BudgetProgress {
    val expenses = budgetExpenses(budget, window)
    val todayDay = today.toEpochDay()
    val spentToDate = expenses.sumOf { if (it.day <= todayDay) it.amountMinor else 0L }
    val pace = if (SmartFeature.BUDGET_PACE in smartFeatures) budget.pace(window, today, spentToDate) else null
    val availability = if (recurrence != null && SmartFeature.DAILY_BUDGET in smartFeatures) {
        // Availability also reserves already recorded future expenses in the current period.
        dailyBudgetAvailability(budget, window, today, recurrence, expenses.sumOf(Movement::amountMinor))
    } else null
    return BudgetProgress(expenses, spentToDate, pace, availability)
}

data class DailyBudgetAvailability(
    val dailyMinor: Long,
    val deficitMinor: Long,
    val scheduledMinor: Long,
    val hasUnknownAmounts: Boolean,
)

fun FinanceSnapshot.dailyBudgetAvailability(
    budget: Budget,
    window: BudgetWindow,
    today: LocalDate,
    recurrence: RecurringState,
    spentMinor: Long,
): DailyBudgetAvailability? {
    if (today < window.start || today >= window.endExclusive) return null

    var scheduledMinor = 0L
    var hasUnknownAmounts = false
    for (occurrence in scheduledOccurrences(recurrence, window.start.toEpochDay(), window.endExclusive.toEpochDay()) {
        matchesBudgetExpense(budget, it)
    }) {
        if (occurrence.variableAmount) hasUnknownAmounts = true
        else scheduledMinor += occurrence.template.amountMinor
    }
    val available = budget.limitMinor - spentMinor - scheduledMinor
    val days = window.endExclusive.toEpochDay() - today.toEpochDay()
    return DailyBudgetAvailability(available.coerceAtLeast(0) / days, (-available).coerceAtLeast(0),
        scheduledMinor, hasUnknownAmounts)
}
