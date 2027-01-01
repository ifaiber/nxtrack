package com.saldoclaro.app

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.provider.Settings
import com.saldoclaro.domain.model.AppPreferences
import com.saldoclaro.domain.model.FinanceSnapshot
import com.saldoclaro.domain.model.NotificationPreferences
import com.saldoclaro.domain.rules.BudgetAlert
import com.saldoclaro.domain.rules.CardPaymentAlert
import com.saldoclaro.domain.rules.CardPaymentStatus
import com.saldoclaro.domain.rules.SpendingAlert
import com.saldoclaro.domain.rules.spendingAlertPlan
import com.saldoclaro.ui.R as Strings
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale

/** Budget and card payment alerts. One notification per alert key, which is also its tag. */
internal object SpendingNotifications {
    const val BUDGETS = "budget_alerts"
    const val CARDS = "card_payments"
    private const val NOTIFICATION = 403
    private const val NOTIFIED = "notified"

    fun enabled(context: Context, channel: String): Boolean {
        val manager = context.getSystemService(NotificationManager::class.java)
        return !RecurringReminders.needsPermission(context) && manager.areNotificationsEnabled() &&
            manager.getNotificationChannel(channel)?.importance != NotificationManager.IMPORTANCE_NONE
    }

    /** Whether any kind is switched on and allowed, so that the daily check is worth scheduling. */
    fun active(context: Context, settings: NotificationPreferences): Boolean =
        settings.budgetAlerts && enabled(context, BUDGETS) || settings.cardPayments && enabled(context, CARDS)

    fun openSettings(context: Context, channel: String) {
        val manager = context.getSystemService(NotificationManager::class.java)
        val intent = if (manager.getNotificationChannel(channel) == null) {
            Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
        } else {
            Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_CHANNEL_ID, channel)
        }
        context.startActivity(intent.putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName))
    }

    /** The caller serializes calls. [load] is only used when there is something to decide. */
    suspend fun sync(context: Context, preferences: AppPreferences, load: suspend () -> FinanceSnapshot) {
        val manager = context.getSystemService(NotificationManager::class.java)
        val history = context.getSharedPreferences("spending_notifications", Context.MODE_PRIVATE)
        val notified = if (history.contains(NOTIFIED)) history.getStringSet(NOTIFIED, emptySet()).orEmpty() else null
        val showBudgets = preferences.notifications.budgetAlerts && enabled(context, BUDGETS)
        val showCards = preferences.notifications.cardPayments && enabled(context, CARDS)
        val visible = manager.activeNotifications.filter { it.id == NOTIFICATION }.mapNotNull { it.tag }.toSet()
        if (notified != null && !showBudgets && !showCards) {
            visible.forEach { manager.cancel(it, NOTIFICATION) }
            return
        }
        val data = load()
        val today = LocalDate.now()
        val plan = data.spendingAlertPlan(today, preferences.monthCycle, showBudgets, showCards, notified)
        val current = plan.current.mapTo(mutableSetOf()) { it.key }
        visible.filterNot { it in current }.forEach { manager.cancel(it, NOTIFICATION) }

        val fresh = plan.fresh.mapTo(mutableSetOf()) { it.key }
        // One that is still visible is refreshed in silence; one that was dismissed stays dismissed.
        val posted = plan.current.filter { it.key in fresh || it.key in visible }
        if (posted.isNotEmpty()) {
            val language = Locale.forLanguageTag(preferences.language.tag)
            val localized = context.createConfigurationContext(Configuration(context.resources.configuration).apply {
                setLocale(language)
            })
            val open = Intent(context, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            val content = PendingIntent.getActivity(context, 0, open, PendingIntent.FLAG_IMMUTABLE)
            posted.forEach { alert ->
                val channel = channel(alert)
                manager.createNotificationChannel(NotificationChannel(channel, localized.getString(
                    if (channel == BUDGETS) Strings.string.spending_budget_channel
                    else Strings.string.spending_card_channel), NotificationManager.IMPORTANCE_DEFAULT))
                val (title, message) = text(localized, data, preferences, language, alert)
                manager.notify(alert.key, NOTIFICATION, Notification.Builder(context, channel)
                    .setSmallIcon(android.R.drawable.ic_dialog_info)
                    .setContentTitle(title)
                    .setContentText(message)
                    .setStyle(Notification.BigTextStyle().bigText(message))
                    .setVisibility(Notification.VISIBILITY_PRIVATE)
                    .setContentIntent(content)
                    .setOnlyAlertOnce(alert.key !in fresh)
                    .setAutoCancel(true)
                    .build())
            }
        }
        if (plan.notified != notified) history.edit().putStringSet(NOTIFIED, plan.notified).apply()
    }

    private fun channel(alert: SpendingAlert): String = when (alert) {
        is BudgetAlert -> BUDGETS
        is CardPaymentAlert -> CARDS
    }

    private fun text(
        localized: Context, data: FinanceSnapshot, preferences: AppPreferences, language: Locale, alert: SpendingAlert,
    ): Pair<String, String> {
        val format = preferences.moneyFormat
        return when (alert) {
            is BudgetAlert -> localized.getString(Strings.string.spending_budget_title, alert.budget.name) to
                localized.getString(
                    if (alert.percent >= 100) Strings.string.spending_budget_reached
                    else Strings.string.spending_budget_near,
                    format.format(alert.spentMinor, alert.budget.currency),
                    format.format(alert.budget.limitMinor, alert.budget.currency))
            is CardPaymentAlert -> localized.getString(Strings.string.spending_card_title, alert.account.name) to
                localized.getString(
                    if (alert.statement.status == CardPaymentStatus.OVERDUE) Strings.string.spending_card_overdue
                    else Strings.string.spending_card_due,
                    format.format(alert.statement.dueMinor, alert.account.currency),
                    LocalDate.ofEpochDay(alert.statement.dueDay)
                        .format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(language)))
        }
    }
}
