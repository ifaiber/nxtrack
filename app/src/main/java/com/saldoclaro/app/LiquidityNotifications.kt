package com.saldoclaro.app

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.provider.Settings
import com.saldoclaro.domain.model.Account
import com.saldoclaro.domain.model.AppPreferences
import com.saldoclaro.domain.rules.LiquidityProjection
import com.saldoclaro.ui.R as Strings
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale

internal object LiquidityNotifications {
    private const val CHANNEL = "liquidity_alerts"
    private const val NOTIFICATION = 402

    fun enabled(context: Context): Boolean {
        val manager = context.getSystemService(NotificationManager::class.java)
        return !RecurringReminders.needsPermission(context) && manager.areNotificationsEnabled() &&
            manager.getNotificationChannel(CHANNEL)?.importance != NotificationManager.IMPORTANCE_NONE
    }

    fun openSettings(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java)
        val intent = if (manager.getNotificationChannel(CHANNEL) == null) {
            Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
        } else {
            Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_CHANNEL_ID, CHANNEL)
        }
        context.startActivity(intent.putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName))
    }

    fun clear(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.activeNotifications.filter { it.id == NOTIFICATION }.forEach {
            manager.cancel(it.tag, NOTIFICATION)
        }
        context.getSharedPreferences("liquidity_notifications", Context.MODE_PRIVATE)
            .edit().remove("notified").apply()
    }

    @Synchronized
    fun sync(
        context: Context, accounts: List<Account>, projection: LiquidityProjection, preferences: AppPreferences,
    ) {
        val manager = context.getSystemService(NotificationManager::class.java)
        val prefs = context.getSharedPreferences("liquidity_notifications", Context.MODE_PRIVATE)
        val seen = prefs.getStringSet("notified", emptySet()).orEmpty()
        val enabled = enabled(context)
        val language = Locale.forLanguageTag(preferences.language.tag)
        val localized = context.createConfigurationContext(Configuration(context.resources.configuration).apply {
            setLocale(language)
        })
        if (enabled) {
            manager.createNotificationChannel(NotificationChannel(CHANNEL,
                localized.getString(Strings.string.liquidity_channel), NotificationManager.IMPORTANCE_DEFAULT))
        }
        val alerts = accounts.mapNotNull { account ->
            projection.byAccount[account.id]?.shortage?.let { account to it }
        }
        val keys = if (enabled) alerts.mapTo(mutableSetOf()) { (account, alert) ->
            "${account.id}:${alert.scheduledDay}"
        } else emptySet()
        val activeIds = keys.mapTo(mutableSetOf()) { it.substringBefore(':') }
        seen.map { it.substringBefore(':') }.filterNot { it in activeIds }.forEach { manager.cancel(it, NOTIFICATION) }
        if (enabled) {
            val open = Intent(context, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            val content = PendingIntent.getActivity(context, 0, open, PendingIntent.FLAG_IMMUTABLE)
            val date = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(language)
            val format = preferences.moneyFormat
            val visible = manager.activeNotifications.asSequence()
                .filter { it.id == NOTIFICATION }.map { it.tag }.toSet()
            for ((account, alert) in alerts) {
                val alreadyNotified = "${account.id}:${alert.scheduledDay}" in seen
                if (alreadyNotified && account.id.toString() !in visible) continue
                val message = localized.getString(Strings.string.liquidity_warning,
                    format.format(alert.missingMinor, account.currency), LocalDate.ofEpochDay(alert.day).format(date))
                val notification = Notification.Builder(context, CHANNEL)
                    .setSmallIcon(android.R.drawable.ic_dialog_alert)
                    .setContentTitle(localized.getString(Strings.string.liquidity_notification_title, account.name))
                    .setContentText(message)
                    .setVisibility(Notification.VISIBILITY_PRIVATE)
                    .setContentIntent(content)
                    .setOnlyAlertOnce(alreadyNotified)
                    .setAutoCancel(true)
                    .build()
                manager.notify(account.id.toString(), NOTIFICATION, notification)
            }
        }
        if (keys != seen) prefs.edit().putStringSet("notified", keys).apply()
    }
}
