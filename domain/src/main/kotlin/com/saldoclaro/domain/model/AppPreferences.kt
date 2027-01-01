package com.saldoclaro.domain.model

// Constant names of these enums are persisted: do not rename them.
enum class ThemeMode { SYSTEM, LIGHT, DARK }

enum class AppLanguage(val tag: String, val displayName: String) {
    SPANISH("es-CO", "Español"),
    ENGLISH("en-US", "English"),
}

enum class AppPalette { PETROL, NAVY, FOREST, BURGUNDY }

enum class LogoBackground { PETROL, NAVY, FOREST, BURGUNDY }

data class NotificationPreferences(
    val recurringReminders: Boolean = true,
    val liquidityAlerts: Boolean = true,
    val budgetAlerts: Boolean = true,
    val cardPayments: Boolean = true,
)

data class AppPreferences(
    val currency: CurrencyCode = CurrencyCode.COP,
    val theme: ThemeMode = ThemeMode.DARK,
    val homeLayout: HomeLayout = HomeLayout(),
    val moneyFormat: MoneyFormat = MoneyFormat(),
    val palette: AppPalette = AppPalette.PETROL,
    val logoBackground: LogoBackground = LogoBackground.PETROL,
    val language: AppLanguage = AppLanguage.SPANISH,
    val monthCycle: MonthCycle = MonthCycle(),
    val movementView: MovementView = MovementView.LIST,
    val smallExpenseThresholds: Map<CurrencyCode, Long> = emptyMap(),
    val notifications: NotificationPreferences = NotificationPreferences(),
    val reportLayout: ReportLayout = ReportLayout(),
    val appLock: Boolean = false,
    /** Null lets the widget choose the budget. */
    val widgetBudgetId: Long? = null,
)
