package com.saldoclaro.data.preferences

import android.content.Context
import com.saldoclaro.domain.model.*
import com.saldoclaro.domain.repository.PreferencesRepository
import com.saldoclaro.domain.rules.smallExpenseThresholds
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

class SharedPreferencesRepository(context: Context) : PreferencesRepository {
    private val storage = context.getSharedPreferences("appearance", Context.MODE_PRIVATE)
    private val current = MutableStateFlow(
        AppPreferences(
            CurrencyCode.entries.firstOrNull { it.name == storage.getString("currency", null) } ?: CurrencyCode.COP,
            ThemeMode.entries.firstOrNull { it.name == storage.getString("theme", null) } ?: ThemeMode.DARK,
            HomeLayout.fromStored(storage.getString("homeOrder", null), storage.getString("homeHidden", null)),
            readMoneyFormat(),
            palette = AppPalette.entries.find { it.name == storage.getString("palette", null) } ?: AppPalette.PETROL,
            logoBackground = LogoBackground.entries.find { it.name == storage.getString("logoBackground", null) } ?: LogoBackground.PETROL,
            language = readLanguage(),
            monthCycle = readMonthCycle(),
            movementView = MovementView.entries.find { it.name == storage.getString("movementView", null) }
                ?: MovementView.LIST,
            notifications = readNotifications(),
            appLock = storage.getBoolean("appLock", false),
            widgetBudgetId = storage.getLong("widgetBudgetId", 0L).takeIf { it > 0L },
            reportLayout = ReportLayout.fromStored(storage.getString("reportOrder", null), storage.getString("reportHidden", null)),
            smallExpenseThresholds = CurrencyCode.entries.associateWith { currency ->
                val options = currency.smallExpenseThresholds()
                storage.getLong("smallExpenses_${currency.name}", options[1]).takeIf { it in options } ?: options[1]
            }
        )
    )
    override val preferences = current.asStateFlow()

    override fun update(value: AppPreferences) {
        storage.edit()
            .putString("currency", value.currency.name)
            .putString("theme", value.theme.name)
            .putString("homeOrder", value.homeLayout.order.joinToString(",", transform = HomeSection::name))
            .putString("homeHidden", value.homeLayout.hidden.joinToString(",", transform = HomeSection::name))
            .putString("reportOrder", value.reportLayout.order.joinToString(",") { it.name })
            .putString("reportHidden", value.reportLayout.hidden.joinToString(",") { it.name })
            .putString("moneySeparators", value.moneyFormat.separators.name)
            .putBoolean("currencyFirst", value.moneyFormat.currencyFirst)
            .putBoolean("showDecimalZeros", value.moneyFormat.showZeros)
            .putString("palette", value.palette.name)
            .putString("logoBackground", value.logoBackground.name)
            .putString("language", value.language.name)
            .putInt("monthStartDay", value.monthCycle.startDay)
            .putString("movementView", value.movementView.name)
            .putBoolean("appLock", value.appLock)
            .putLong("widgetBudgetId", value.widgetBudgetId ?: 0L)
            .putBoolean(recurringReminderKey, value.notifications.recurringReminders)
            .putBoolean(liquidityAlertsKey, value.notifications.liquidityAlerts)
            .putBoolean(budgetAlertsKey, value.notifications.budgetAlerts)
            .putBoolean(cardPaymentsKey, value.notifications.cardPayments)
            .also { editor ->
                value.smallExpenseThresholds.forEach { (currency, threshold) ->
                    editor.putLong("smallExpenses_${currency.name}", threshold)
                }
            }.apply()
        current.value = value
    }

    private fun readNotifications() = NotificationPreferences(
        recurringReminders = storage.getBoolean(recurringReminderKey, true),
        liquidityAlerts = storage.getBoolean(liquidityAlertsKey, true),
        budgetAlerts = storage.getBoolean(budgetAlertsKey, true),
        cardPayments = storage.getBoolean(cardPaymentsKey, true),
    )

    private fun readMoneyFormat() = MoneyFormat(
        MoneySeparators.entries.firstOrNull { it.name == storage.getString("moneySeparators", null) }
            ?: MoneySeparators.POINT_THOUSANDS,
        storage.getBoolean("currencyFirst", true),
        storage.getBoolean("showDecimalZeros", false)
    )

    private fun readMonthCycle() = MonthCycle(storage.getInt("monthStartDay", 1).coerceIn(1, 31))

    private fun readLanguage(): AppLanguage {
        val saved = storage.getString("language", null)
        return AppLanguage.entries.find { it.name == saved } ?: AppLanguage.SPANISH
    }

    private companion object {
        const val recurringReminderKey = "notify_recurring_reminders"
        const val liquidityAlertsKey = "notify_liquidity_alerts"
        const val budgetAlertsKey = "notify_budget_alerts"
        const val cardPaymentsKey = "notify_card_payments"
    }
}
