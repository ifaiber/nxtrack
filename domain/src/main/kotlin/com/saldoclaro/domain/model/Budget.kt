package com.saldoclaro.domain.model

enum class BudgetUnit(val label: String) {
    DAY("Días"), WEEK("Semanas"), MONTH("Meses"), YEAR("Años")
}

data class Budget(
    val id: Long = 0,
    val name: String,
    val currency: CurrencyCode,
    val limitMinor: Long,
    val accountIds: Set<String> = emptySet(),
    val categoryIds: Set<String> = emptySet(),
    val startDay: Long? = null,
    val interval: Int = 1,
    val unit: BudgetUnit = BudgetUnit.MONTH,
    val directCategoryIds: Set<String> = emptySet(),
) {
    val coversAllExpenses: Boolean get() = categoryIds.isEmpty() && directCategoryIds.isEmpty()
    val selectedCategoryIds: Set<String> get() = categoryIds + directCategoryIds
}
