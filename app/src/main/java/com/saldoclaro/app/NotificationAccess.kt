package com.saldoclaro.app

import android.content.Context
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import com.saldoclaro.domain.model.NotificationPreferences

/** Android notification permission state and the actions that request it. */
internal class NotificationAccess(
    val recurringEnabled: Boolean,
    val liquidityEnabled: Boolean,
    val enableRecurring: (() -> Unit)?,
    val enableLiquidity: (() -> Unit)?,
    val refresh: () -> Unit,
)

@Composable
internal fun rememberNotificationAccess(settings: NotificationPreferences): NotificationAccess {
    val context = LocalContext.current
    var notificationsEnabled by remember { mutableStateOf(RecurringReminders.enabled(context)) }
    var liquidityNotificationsEnabled by remember { mutableStateOf(LiquidityNotifications.enabled(context)) }
    val refresh = {
        notificationsEnabled = RecurringReminders.enabled(context)
        liquidityNotificationsEnabled = LiquidityNotifications.enabled(context)
    }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { refresh() }
    LaunchedEffect(context) {
        val permissions = context.getSharedPreferences("notification_permissions", Context.MODE_PRIVATE)
        if (!permissions.getBoolean("requested_on_start", false) && RecurringReminders.needsPermission(context) &&
            (settings.recurringReminders || settings.liquidityAlerts)
        ) {
            permissions.edit().putBoolean("requested_on_start", true).apply()
            permission.launch(android.Manifest.permission.POST_NOTIFICATIONS)
        }
    }
    val enableRecurring: (() -> Unit)? = if (notificationsEnabled) null else {
        {
            if (RecurringReminders.needsPermission(context)) {
                permission.launch(android.Manifest.permission.POST_NOTIFICATIONS)
            } else {
                RecurringReminders.openSettings(context)
            }
        }
    }
    val enableLiquidity: (() -> Unit)? = if (liquidityNotificationsEnabled) null else {
        {
            if (RecurringReminders.needsPermission(context)) {
                permission.launch(android.Manifest.permission.POST_NOTIFICATIONS)
            } else {
                LiquidityNotifications.openSettings(context)
            }
        }
    }
    return NotificationAccess(notificationsEnabled, liquidityNotificationsEnabled, enableRecurring, enableLiquidity, refresh)
}
