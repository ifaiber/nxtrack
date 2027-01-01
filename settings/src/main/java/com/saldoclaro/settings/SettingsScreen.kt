package com.saldoclaro.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.saldoclaro.domain.model.AppLanguage
import com.saldoclaro.domain.model.AppPalette
import com.saldoclaro.domain.model.AppPreferences
import com.saldoclaro.domain.model.Budget
import com.saldoclaro.domain.model.CurrencyCode
import com.saldoclaro.domain.model.LogoBackground
import com.saldoclaro.domain.model.MonthCycle
import com.saldoclaro.domain.model.MovementView
import com.saldoclaro.domain.model.ThemeMode
import com.saldoclaro.domain.rules.smallExpenseThresholds
import com.saldoclaro.ui.*
import com.saldoclaro.ui.R as Strings
import java.time.LocalDate

enum class SettingsSection(val title: Int, val icon: ImageVector? = null) {
    CURRENCY(Strings.string.copy_moneda_principal),
    APPEARANCE(Strings.string.copy_tema, Icons.Default.Settings),
    LANGUAGE(Strings.string.language, Icons.Default.Menu),
    NOTIFICATIONS(Strings.string.notification_settings, Icons.Default.Notifications),
    BACKUP(Strings.string.settings_backup),
    SECURITY(Strings.string.security_title, Icons.Default.Lock),
    MONTH_CYCLE(Strings.string.month_cycle, Icons.Default.DateRange),
    MOVEMENTS(Strings.string.movement_view, Icons.AutoMirrored.Filled.List),
    SMALL_EXPENSES(Strings.string.report_small_settings, Icons.Default.Star),
    ASSISTANT(Strings.string.assistant_title, Icons.Default.Face),
    QUICK_EXPENSE(Strings.string.quick_expense, Icons.Default.AddCircle),
    ACCOUNTS(Strings.string.copy_cuentas),
    BUDGETS(Strings.string.copy_presupuestos, Icons.Default.CheckCircle),
    ABOUT(Strings.string.settings_about, Icons.Default.Info),
}

@Composable
fun SettingsScreen(value: AppPreferences, version: String, onBack: () -> Unit, onOpen: (SettingsSection) -> Unit) {
    val text = uiStrings()

    Page(text(Strings.string.settings_title), onBack = onBack) {
        val groups = listOf(
            listOf(SettingsSection.CURRENCY, SettingsSection.APPEARANCE, SettingsSection.LANGUAGE,
                SettingsSection.NOTIFICATIONS, SettingsSection.BACKUP, SettingsSection.SECURITY),
            listOf(SettingsSection.MONTH_CYCLE, SettingsSection.MOVEMENTS, SettingsSection.SMALL_EXPENSES,
                SettingsSection.ASSISTANT, SettingsSection.QUICK_EXPENSE),
            listOf(SettingsSection.ACCOUNTS, SettingsSection.BUDGETS, SettingsSection.ABOUT),
        )
        groups.forEach { group ->
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
            ) {
                group.forEach { section ->
                    val detail = when (section) {
                        SettingsSection.CURRENCY -> text(currencyLabel(value.currency))
                        SettingsSection.APPEARANCE -> text(value.theme.label)
                        SettingsSection.LANGUAGE -> value.language.displayName
                        SettingsSection.MOVEMENTS -> text(movementViewLabel(value.movementView))
                        SettingsSection.ABOUT -> version
                        else -> null
                    }
                    val icon = when (section) {
                        SettingsSection.CURRENCY -> painterResource(Strings.drawable.ic_account_cash)
                        SettingsSection.BACKUP -> painterResource(Strings.drawable.ic_backup_cloud)
                        SettingsSection.ACCOUNTS -> painterResource(Strings.drawable.ic_account_bank)
                        else -> rememberVectorPainter(requireNotNull(section.icon))
                    }
                    SettingsRow(text(section.title), detail, icon) { onOpen(section) }
                }
            }
        }
    }
}

@Composable
private fun SettingsRow(title: String, detail: String?, icon: Painter, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick)
            .heightIn(min = 56.dp).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            detail?.let {
                Text(it, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
            }
        }
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
fun SettingsSectionScreen(
    section: SettingsSection, value: AppPreferences, version: String, onBack: () -> Unit,
    onChange: (AppPreferences) -> Unit, onAddQuickExpenseTile: (() -> Unit)?,
    enableRecurringInAndroid: (() -> Unit)?, enableLiquidityInAndroid: (() -> Unit)?,
    enableBudgetsInAndroid: (() -> Unit)?, enableCardsInAndroid: (() -> Unit)?,
    /** Null when the phone has no screen lock, which the app lock relies on. */
    enableAppLock: (() -> Unit)?,
    budgets: List<Budget>,
) {
    val text = uiStrings()
    Page(text(section.title), onBack = onBack) {
        when (section) {
            SettingsSection.CURRENCY -> CurrencySettings(value, onChange)
            SettingsSection.APPEARANCE -> Panel {
                Picker(text(Strings.string.copy_tema), ThemeMode.entries, value.theme, { text(it.label) }) {
                    onChange(value.copy(theme = it))
                }
                Picker(text(Strings.string.primary_color), AppPalette.entries, value.palette,
                    { text(paletteLabel(it.name)) }) { onChange(value.copy(palette = it)) }
                Picker(text(Strings.string.logo_background), LogoBackground.entries, value.logoBackground,
                    { text(paletteLabel(it.name)) }) { onChange(value.copy(logoBackground = it)) }
                SaldoLogo(value.logoBackground, 48.dp)
            }
            SettingsSection.LANGUAGE -> Panel {
                Picker(text(Strings.string.language), AppLanguage.entries, value.language, AppLanguage::displayName) {
                    onChange(value.copy(language = it))
                }
            }
            SettingsSection.MONTH_CYCLE -> Panel {
                Picker(text(Strings.string.month_start_day), (1..31).toList(), value.monthCycle.startDay, Int::toString) {
                    onChange(value.copy(monthCycle = MonthCycle(it)))
                }
                val current = value.monthCycle.window(value.monthCycle.monthContaining(LocalDate.now()))
                Text(text(Strings.string.month_cycle_current, current.dateLabel()), style = MaterialTheme.typography.bodyMedium)
                Text(text(Strings.string.month_cycle_hint), style = MaterialTheme.typography.bodySmall)
            }
            SettingsSection.MOVEMENTS -> Panel {
                Picker(text(Strings.string.movement_view), MovementView.entries, value.movementView, {
                    text(movementViewLabel(it))
                }) { onChange(value.copy(movementView = it)) }
            }
            SettingsSection.SMALL_EXPENSES -> Panel {
                val moneyFormat = LocalMoneyFormat.current
                CurrencyCode.entries.forEach { currency ->
                    val options = currency.smallExpenseThresholds()
                    Picker(currency.name, options, value.smallExpenseThresholds[currency] ?: options[1],
                        { moneyFormat.format(it, currency) }) { threshold ->
                        onChange(value.copy(smallExpenseThresholds = value.smallExpenseThresholds + (currency to threshold)))
                    }
                }
            }
            SettingsSection.NOTIFICATIONS -> NotificationsPanel(value.notifications, { onChange(value.copy(notifications = it)) },
                enableRecurringInAndroid, enableLiquidityInAndroid, enableBudgetsInAndroid, enableCardsInAndroid)
            SettingsSection.SECURITY -> SecurityPanel(value.appLock, enableAppLock) {
                onChange(value.copy(appLock = false))
            }
            SettingsSection.QUICK_EXPENSE -> Panel {
                if (onAddQuickExpenseTile == null) {
                    Text(text(Strings.string.quick_expense_tile_manual))
                } else {
                    TextButton(onClick = onAddQuickExpenseTile) { Text(text(Strings.string.quick_expense_add_tile)) }
                }
                // Zero stands for the automatic choice; a saved budget that no longer exists falls back to it.
                Picker(text(Strings.string.widget_budget), listOf(0L) + budgets.map(Budget::id),
                    budgets.find { it.id == value.widgetBudgetId }?.id ?: 0L,
                    { id -> budgets.find { it.id == id }?.name ?: text(Strings.string.widget_budget_automatic) }) { id ->
                    onChange(value.copy(widgetBudgetId = id.takeIf { it != 0L }))
                }
                Text(text(Strings.string.widget_budget_hint), style = MaterialTheme.typography.bodySmall)
            }
            SettingsSection.ABOUT -> Panel {
                SaldoLogo(value.logoBackground, 48.dp)
                AmountRow(text(Strings.string.copy_version_de_la_aplicacion), version)
            }
            SettingsSection.ACCOUNTS, SettingsSection.BUDGETS, SettingsSection.BACKUP, SettingsSection.ASSISTANT -> Unit
        }
    }
}

@Composable
private fun CurrencySettings(value: AppPreferences, onChange: (AppPreferences) -> Unit) {
    val text = uiStrings()
    var editingMoneyFormat by rememberSaveable { mutableStateOf(false) }
    Panel {
        Picker(text(Strings.string.copy_moneda_principal), CurrencyCode.entries, value.currency, {
            text(currencyLabel(it))
        }) { onChange(value.copy(currency = it)) }
        Text(text(Strings.string.copy_se_usa_por_defecto_en_el_analisis_y_al_crear_cuentas_o_presupuestos_los_saldos_se_muestran_por_moneda),
            style = MaterialTheme.typography.bodySmall)
        SelectField(text(Strings.string.copy_formato_de_moneda), value.moneyFormat.format(123456700L, value.currency)) {
            editingMoneyFormat = true
        }
    }
    if (editingMoneyFormat) {
        MoneyFormatDialog(value.moneyFormat, value.currency, { editingMoneyFormat = false }) { format ->
            onChange(value.copy(moneyFormat = format))
            editingMoneyFormat = false
        }
    }
}

private fun currencyLabel(currency: CurrencyCode): Int = when (currency) {
    CurrencyCode.COP -> Strings.string.copy_cop_peso_colombiano
    CurrencyCode.USD -> Strings.string.copy_usd_dolar_estadounidense
}

private fun movementViewLabel(view: MovementView): Int = when (view) {
    MovementView.LIST -> Strings.string.movement_view_list
    MovementView.CALENDAR -> Strings.string.movement_view_calendar
}

private fun paletteLabel(name: String): Int = when (name) {
    "NAVY" -> Strings.string.navy
    "FOREST" -> Strings.string.forest
    "BURGUNDY" -> Strings.string.burgundy
    else -> Strings.string.petrol
}
