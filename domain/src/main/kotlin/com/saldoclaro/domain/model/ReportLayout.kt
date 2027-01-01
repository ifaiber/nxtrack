package com.saldoclaro.domain.model

enum class ReportSection {
    DAILY_ACTIVITY, DAILY_AVERAGE, MONTHLY_COMPARISON, SAVINGS_RATE, EXPENSE_MIX, CATEGORIES, INSIGHTS
}

data class ReportLayout(
    val order: List<ReportSection> = ReportSection.entries,
    val hidden: Set<ReportSection> = emptySet(),
) {
    val visible: List<ReportSection> get() = order.filterNot(hidden::contains)

    companion object {
        fun fromStored(order: String?, hidden: String?): ReportLayout {
            fun parse(value: String?) = value.orEmpty().split(',').mapNotNull { name ->
                ReportSection.entries.find { it.name == name }
            }
            val savedOrder = parse(order).distinct()
            val hiddenSections = parse(hidden).toSet()
            return ReportLayout(savedOrder + ReportSection.entries.filterNot(savedOrder::contains), hiddenSections)
        }
    }
}
