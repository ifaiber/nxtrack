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
    val budgetsEnabled: Boolean,
    val cardsEnabled: Boolean,
    val enableRecurring: (() -> Unit)?,
    val enableLiquidity: (() -> Unit)?,
    val enableBudgets: (() -> Unit)?,
    val enableCards: (() -> Unit)?,
    val refresh: () -> Unit,
)

@Composable
internal fun rememberNotificationAccess(settings: NotificationPreferences): NotificationAccess {
    val context = LocalContext.current
    var recurring by remember { mutableStateOf(RecurringReminders.enabled(context)) }
    var liquidity by remember { mutableStateOf(LiquidityNotifications.enabled(context)) }
    var budgets by remember { mutableStateOf(SpendingNotifications.enabled(context, SpendingNotifications.BUDGETS)) }
    var cards by remember { mutableStateOf(SpendingNotifications.enabled(context, SpendingNotifications.CARDS)) }
    val refresh = {
        recurring = RecurringReminders.enabled(context)
        liquidity = LiquidityNotifications.enabled(context)
        budgets = SpendingNotifications.enabled(context, SpendingNotifications.BUDGETS)
        cards = SpendingNotifications.enabled(context, SpendingNotifications.CARDS)
    }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { refresh() }
    LaunchedEffect(context) {
        val permissions = context.getSharedPreferences("notification_permissions", Context.MODE_PRIVATE)
        if (!permissions.getBoolean("requested_on_start", false) && RecurringReminders.needsPermission(context) &&
            (settings.recurringReminders || settings.liquidityAlerts || settings.budgetAlerts || settings.cardPayments)
        ) {
            permissions.edit().putBoolean("requested_on_start", true).apply()
            permission.launch(android.Manifest.permission.POST_NOTIFICATIONS)
        }
    }
    // Null when there is nothing to allow.
    fun enable(enabled: Boolean, openSettings: (Context) -> Unit): (() -> Unit)? = if (enabled) null else {
        {
            if (RecurringReminders.needsPermission(context)) {
                permission.launch(android.Manifest.permission.POST_NOTIFICATIONS)
            } else {
                openSettings(context)
            }
        }
    }
    return NotificationAccess(
        recurring, liquidity, budgets, cards,
        enable(recurring, RecurringReminders::openSettings),
        enable(liquidity, LiquidityNotifications::openSettings),
        enable(budgets) { SpendingNotifications.openSettings(it, SpendingNotifications.BUDGETS) },
        enable(cards) { SpendingNotifications.openSettings(it, SpendingNotifications.CARDS) },
        refresh,
    )
}
