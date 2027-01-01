package com.saldoclaro.domain.model

enum class SmartFeature(val preferenceKey: String) {
    BALANCE_PROJECTION("balanceProjection"),
    DAILY_BUDGET("dailyBudget"),
    BUDGET_PACE("budgetPace"),
    CATEGORY_COMPARISON("categoryComparison"),
    FINANCIAL_HEALTH("financialHealth"),
    SMALL_EXPENSES("smallExpenses"),
    RECURRENCE_SUGGESTIONS("recurrenceSuggestions"),
}

val defaultSmartFeatures: Set<SmartFeature> = SmartFeature.entries.toSet()
