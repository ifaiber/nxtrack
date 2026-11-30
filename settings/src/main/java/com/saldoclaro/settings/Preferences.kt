package com.saldoclaro.settings

import android.content.Context
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import com.saldoclaro.core.MonthCycle
import com.saldoclaro.core.MovementView
import com.saldoclaro.core.SmartFeature
import com.saldoclaro.core.defaultSmartFeatures
import com.saldoclaro.core.MoneyFormat
import com.saldoclaro.core.MoneySeparators
import com.saldoclaro.core.CurrencyCode
import com.saldoclaro.core.smallExpenseThresholds
import com.saldoclaro.ui.LocalMoneyFormat
import com.saldoclaro.core.ReportLayout
import com.saldoclaro.core.HomeLayout
import com.saldoclaro.core.HomeSection
import com.saldoclaro.ui.AmountRow
import com.saldoclaro.ui.Page
import com.saldoclaro.ui.Panel
import com.saldoclaro.ui.Picker
import com.saldoclaro.ui.SelectField
import com.saldoclaro.ui.AppLanguage
import com.saldoclaro.ui.AppPalette
import com.saldoclaro.ui.LogoBackground
import com.saldoclaro.ui.SaldoLogo
import com.saldoclaro.ui.uiStrings
import com.saldoclaro.ui.dateLabel
import java.time.LocalDate
import com.saldoclaro.ui.R as Strings
import androidx.compose.ui.unit.dp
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

@Composable
fun OptionsScreen(
    value: AppPreferences, version: String, onBack: () -> Unit, onChange: (AppPreferences) -> Unit,
    onAccounts: () -> Unit, onBudgets: () -> Unit, onAddQuickExpenseTile: (() -> Unit)? = null,
    onAssistantSettings: () -> Unit,
    enableRecurringInAndroid: (() -> Unit)? = null, enableLiquidityInAndroid: (() -> Unit)? = null,
) {
    val text = uiStrings()
    val moneyFormat = LocalMoneyFormat.current
    var editingMoneyFormat by rememberSaveable { mutableStateOf(false) }
    Page(text(Strings.string.copy_opciones), onBack = onBack) {
        Panel {
            Text(text(Strings.string.copy_moneda_y_apariencia), style = MaterialTheme.typography.titleLarge)
            Picker(text(Strings.string.copy_moneda_principal), CurrencyCode.entries, value.currency, {
                when (it) {
                    CurrencyCode.COP -> text(Strings.string.copy_cop_peso_colombiano)
                    CurrencyCode.USD -> text(Strings.string.copy_usd_dolar_estadounidense)
                }
            }) { onChange(value.copy(currency = it)) }
            Text(text(Strings.string.copy_se_usa_por_defecto_en_el_analisis_y_al_crear_cuentas_o_presupuestos_los_saldos_se_muestran_por_moneda),
                style = MaterialTheme.typography.bodySmall)
            Picker(text(Strings.string.copy_tema), ThemeMode.entries, value.theme, { text(it.label) }) { onChange(value.copy(theme = it)) }
            SelectField(text(Strings.string.copy_formato_de_moneda), value.moneyFormat.format(123456700L, value.currency)) {
                editingMoneyFormat = true
            }
            Picker(text(Strings.string.primary_color), AppPalette.entries, value.palette,
                { text(paletteLabel(it.name)) }) { onChange(value.copy(palette = it)) }
            Picker(text(Strings.string.logo_background), LogoBackground.entries, value.logoBackground,
                { text(paletteLabel(it.name)) }) { onChange(value.copy(logoBackground = it)) }
            SaldoLogo(value.logoBackground, 48.dp)
            Picker(text(Strings.string.language), AppLanguage.entries, value.language, AppLanguage::displayName) {
                onChange(value.copy(language = it))
            }
        }
        Panel {
            Text(text(Strings.string.month_cycle), style = MaterialTheme.typography.titleLarge)
            Picker(text(Strings.string.month_start_day), (1..31).toList(), value.monthCycle.startDay, Int::toString) {
                onChange(value.copy(monthCycle = MonthCycle(it)))
            }
            val current = value.monthCycle.window(value.monthCycle.monthContaining(LocalDate.now()))
            Text(text(Strings.string.month_cycle_current, current.dateLabel()), style = MaterialTheme.typography.bodyMedium)
            Text(text(Strings.string.month_cycle_hint), style = MaterialTheme.typography.bodySmall)
        }
        Panel {
            Picker(text(Strings.string.movement_view), MovementView.entries, value.movementView, {
                text(if (it == MovementView.LIST) Strings.string.movement_view_list else Strings.string.movement_view_calendar)
            }) { onChange(value.copy(movementView = it)) }
        }
        SmartFeaturesPanel(value.smartFeatures, { onChange(value.copy(smartFeatures = it)) }) {
            Text(text(Strings.string.report_small_settings), style = MaterialTheme.typography.titleLarge)
            CurrencyCode.entries.forEach { currency ->
                val options = currency.smallExpenseThresholds()
                Picker(currency.name, options, value.smallExpenseThresholds[currency] ?: options[1],
                    { moneyFormat.format(it, currency) }) { threshold ->
                    onChange(value.copy(smallExpenseThresholds = value.smallExpenseThresholds + (currency to threshold)))
                }
            }
        }
        NotificationsPanel(value.notifications, { onChange(value.copy(notifications = it)) },
            enableRecurringInAndroid, enableLiquidityInAndroid)
        if (HomeSection.ACCOUNTS in value.homeLayout.hidden || HomeSection.BUDGETS in value.homeLayout.hidden) {
            Panel {
                if (HomeSection.ACCOUNTS in value.homeLayout.hidden) TextButton(onClick = onAccounts) { Text(text(Strings.string.copy_administrar_cuentas)) }
                if (HomeSection.BUDGETS in value.homeLayout.hidden) TextButton(onClick = onBudgets) { Text(text(Strings.string.copy_ver_presupuestos)) }
            }
        }
        Panel {
            Text(text(Strings.string.quick_expense), style = MaterialTheme.typography.titleLarge)
            if (onAddQuickExpenseTile == null) {
                Text(text(Strings.string.quick_expense_tile_manual))
            } else {
                TextButton(onClick = onAddQuickExpenseTile) { Text(text(Strings.string.quick_expense_add_tile)) }
            }
        }
        Panel {
            TextButton(onClick = onAssistantSettings) { Text(text(Strings.string.assistant_title)) }
        }
        Panel { AmountRow(text(Strings.string.copy_version_de_la_aplicacion), version) }
    }
    if (editingMoneyFormat) {
        MoneyFormatDialog(value.moneyFormat, value.currency, { editingMoneyFormat = false }) { format ->
            onChange(value.copy(moneyFormat = format))
            editingMoneyFormat = false
        }
    }
}

private fun paletteLabel(name: String): Int = when (name) {
    "NAVY" -> Strings.string.navy
    "FOREST" -> Strings.string.forest
    "BURGUNDY" -> Strings.string.burgundy
    else -> Strings.string.petrol
}
