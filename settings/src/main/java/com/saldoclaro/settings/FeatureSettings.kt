package com.saldoclaro.settings

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.saldoclaro.core.SmartFeature
import com.saldoclaro.ui.Panel
import com.saldoclaro.ui.R as Strings
import com.saldoclaro.ui.uiStrings

data class NotificationPreferences(
    val recurringReminders: Boolean = true,
    val liquidityAlerts: Boolean = true,
)

private val featureLabels = mapOf(
    SmartFeature.BALANCE_PROJECTION to Strings.string.liquidity_projected,
    SmartFeature.DAILY_BUDGET to Strings.string.smart_daily_budget,
    SmartFeature.BUDGET_PACE to Strings.string.smart_budget_pace,
    SmartFeature.CATEGORY_COMPARISON to Strings.string.smart_category_comparison,
    SmartFeature.FINANCIAL_HEALTH to Strings.string.smart_financial_health,
    SmartFeature.SMALL_EXPENSES to Strings.string.smart_small_expenses,
    SmartFeature.RECURRENCE_SUGGESTIONS to Strings.string.smart_recurrence_suggestions,
)

@Composable
internal fun SmartFeaturesPanel(
    enabled: Set<SmartFeature>,
    onChange: (Set<SmartFeature>) -> Unit,
    smallExpenseOptions: @Composable () -> Unit,
) {
    val text = uiStrings()
    Panel {
        Text(text(Strings.string.smart_features), style = MaterialTheme.typography.titleLarge)
        SmartFeature.entries.forEach { feature ->
            PreferenceSwitch(text(featureLabels.getValue(feature)), feature in enabled) { checked ->
                onChange(if (checked) enabled + feature else enabled - feature)
            }
        }
        if (SmartFeature.SMALL_EXPENSES in enabled) {
            HorizontalDivider()
            smallExpenseOptions()
        }
    }
}

@Composable
internal fun NotificationsPanel(
    value: NotificationPreferences,
    onChange: (NotificationPreferences) -> Unit,
    enableRecurringInAndroid: (() -> Unit)?,
    enableLiquidityInAndroid: (() -> Unit)?,
) {
    val text = uiStrings()
    Panel {
        Text(text(Strings.string.notification_settings), style = MaterialTheme.typography.titleLarge)
        PreferenceSwitch(text(Strings.string.notification_recurring), value.recurringReminders) {
            onChange(value.copy(recurringReminders = it))
        }
        if (value.recurringReminders && enableRecurringInAndroid != null) AndroidNotificationAction(enableRecurringInAndroid)
        HorizontalDivider()
        PreferenceSwitch(text(Strings.string.liquidity_channel), value.liquidityAlerts) {
            onChange(value.copy(liquidityAlerts = it))
        }
        if (value.liquidityAlerts && enableLiquidityInAndroid != null) AndroidNotificationAction(enableLiquidityInAndroid)
        Text(text(Strings.string.notification_settings_hint), style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun AndroidNotificationAction(onClick: () -> Unit) {
    val text = uiStrings()
    TextButton(onClick = onClick) { Text(text(Strings.string.notification_enable_android)) }
}

@Composable
private fun PreferenceSwitch(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp).toggleable(checked, role = Role.Switch, onValueChange = onChange),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = null)
    }
}
