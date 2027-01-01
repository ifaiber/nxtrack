package com.saldoclaro.settings

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.saldoclaro.domain.model.NotificationPreferences
import com.saldoclaro.ui.Panel
import com.saldoclaro.ui.R as Strings
import com.saldoclaro.ui.uiStrings

@Composable
internal fun NotificationsPanel(
    value: NotificationPreferences,
    onChange: (NotificationPreferences) -> Unit,
    enableRecurringInAndroid: (() -> Unit)?,
    enableLiquidityInAndroid: (() -> Unit)?,
    enableBudgetsInAndroid: (() -> Unit)?,
    enableCardsInAndroid: (() -> Unit)?,
) {
    val text = uiStrings()
    Panel {
        PreferenceSwitch(text(Strings.string.notification_recurring), value.recurringReminders) {
            onChange(value.copy(recurringReminders = it))
        }
        if (value.recurringReminders && enableRecurringInAndroid != null) AndroidNotificationAction(enableRecurringInAndroid)
        HorizontalDivider()
        PreferenceSwitch(text(Strings.string.liquidity_channel), value.liquidityAlerts) {
            onChange(value.copy(liquidityAlerts = it))
        }
        if (value.liquidityAlerts && enableLiquidityInAndroid != null) AndroidNotificationAction(enableLiquidityInAndroid)
        HorizontalDivider()
        PreferenceSwitch(text(Strings.string.spending_budget_channel), value.budgetAlerts) {
            onChange(value.copy(budgetAlerts = it))
        }
        if (value.budgetAlerts && enableBudgetsInAndroid != null) AndroidNotificationAction(enableBudgetsInAndroid)
        HorizontalDivider()
        PreferenceSwitch(text(Strings.string.spending_card_channel), value.cardPayments) {
            onChange(value.copy(cardPayments = it))
        }
        if (value.cardPayments && enableCardsInAndroid != null) AndroidNotificationAction(enableCardsInAndroid)
        Text(text(Strings.string.notification_settings_hint), style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
internal fun SecurityPanel(enabled: Boolean, enable: (() -> Unit)?, disable: () -> Unit) {
    val text = uiStrings()
    Panel {
        PreferenceSwitch(text(Strings.string.security_app_lock), enabled, enabled || enable != null) {
            if (it) enable?.invoke() else disable()
        }
        if (enable == null) {
            Text(text(if (enabled) Strings.string.security_lock_removed else Strings.string.security_needs_screen_lock),
                color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
        }
        Text(text(Strings.string.security_app_lock_hint), style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun AndroidNotificationAction(onClick: () -> Unit) {
    val text = uiStrings()
    TextButton(onClick = onClick) { Text(text(Strings.string.notification_enable_android)) }
}

@Composable
private fun PreferenceSwitch(label: String, checked: Boolean, enabled: Boolean = true, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp).toggleable(checked, enabled, Role.Switch, onChange),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = null, enabled = enabled)
    }
}
