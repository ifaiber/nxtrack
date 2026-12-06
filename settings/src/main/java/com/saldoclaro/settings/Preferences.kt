package com.saldoclaro.settings

import android.content.Context
import com.saldoclaro.core.MonthCycle
import com.saldoclaro.core.MovementView
import com.saldoclaro.core.SmartFeature
import com.saldoclaro.core.defaultSmartFeatures
import com.saldoclaro.core.MoneyFormat
import com.saldoclaro.core.MoneySeparators
import com.saldoclaro.core.CurrencyCode
import com.saldoclaro.core.smallExpenseThresholds
import com.saldoclaro.core.ReportLayout
import com.saldoclaro.core.HomeLayout
import com.saldoclaro.core.HomeSection
import com.saldoclaro.ui.AppLanguage
import com.saldoclaro.ui.AppPalette
import com.saldoclaro.ui.LogoBackground
import com.saldoclaro.ui.R as Strings
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class ThemeMode(val label: Int) {
    SYSTEM(Strings.string.copy_sistema), LIGHT(Strings.string.copy_claro), DARK(Strings.string.copy_oscuro)
}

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
    val smartFeatures: Set<SmartFeature> = defaultSmartFeatures,
    val notifications: NotificationPreferences = NotificationPreferences(),
    val reportLayout: ReportLayout = ReportLayout(),
)

class PreferencesStore(context: Context) {
    private val storage = preferenceStorage(context)
    private val current = MutableStateFlow(
        AppPreferences(
            CurrencyCode.entries.firstOrNull { it.name == storage.getString("currency", null) } ?: CurrencyCode.COP,
            ThemeMode.entries.firstOrNull { it.name == storage.getString("theme", null) } ?: ThemeMode.DARK,
            HomeLayout.fromStored(storage.getString("homeOrder", null), storage.getString("homeHidden", null)),
            readMoneyFormat(context),
            palette = AppPalette.entries.find { it.name == storage.getString("palette", null) } ?: AppPalette.PETROL,
            logoBackground = LogoBackground.entries.find { it.name == storage.getString("logoBackground", null) } ?: LogoBackground.PETROL,
            language = readLanguage(context),
            monthCycle = readMonthCycle(context),
            movementView = MovementView.entries.find { it.name == storage.getString("movementView", null) }
                ?: MovementView.LIST,
            smartFeatures = SmartFeature.entries.filterTo(mutableSetOf()) {
                storage.getBoolean("smart_${it.preferenceKey}", true)
            },
            notifications = readNotifications(context),
            reportLayout = ReportLayout.fromStored(storage.getString("reportOrder", null), storage.getString("reportHidden", null)),
            smallExpenseThresholds = CurrencyCode.entries.associateWith { currency ->
                val options = currency.smallExpenseThresholds()
                storage.getLong("smallExpenses_${currency.name}", options[1]).takeIf { it in options } ?: options[1]
            }
        )
    )
    val preferences = current.asStateFlow()

    fun update(value: AppPreferences) {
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
            .putBoolean(recurringReminderKey, value.notifications.recurringReminders)
            .putBoolean(liquidityAlertsKey, value.notifications.liquidityAlerts)
            .also { editor ->
                SmartFeature.entries.forEach { feature ->
                    editor.putBoolean("smart_${feature.preferenceKey}", feature in value.smartFeatures)
                }
                value.smallExpenseThresholds.forEach { (currency, threshold) ->
                    editor.putLong("smallExpenses_${currency.name}", threshold)
                }
            }.apply()
        current.value = value
    }

    companion object {
        private const val recurringReminderKey = "notify_recurring_reminders"
        private const val liquidityAlertsKey = "notify_liquidity_alerts"

        fun readNotifications(context: Context): NotificationPreferences = preferenceStorage(context).let { storage ->
            NotificationPreferences(
                recurringReminders = storage.getBoolean(recurringReminderKey, true),
                liquidityAlerts = storage.getBoolean(liquidityAlertsKey, true),
            )
        }

        private fun preferenceStorage(context: Context) =
            context.getSharedPreferences("appearance", Context.MODE_PRIVATE)

        fun readMoneyFormat(context: Context): MoneyFormat {
            val stored = preferenceStorage(context)
            return MoneyFormat(
                MoneySeparators.entries.firstOrNull { it.name == stored.getString("moneySeparators", null) }
                    ?: MoneySeparators.POINT_THOUSANDS,
                stored.getBoolean("currencyFirst", true),
                stored.getBoolean("showDecimalZeros", false)
            )
        }

        fun readMonthCycle(context: Context): MonthCycle =
            MonthCycle(preferenceStorage(context).getInt("monthStartDay", 1).coerceIn(1, 31))

        fun readLanguage(context: Context): AppLanguage {
            val saved = preferenceStorage(context).getString("language", null)
            return AppLanguage.entries.find { it.name == saved } ?: AppLanguage.SPANISH
        }
    }
}
