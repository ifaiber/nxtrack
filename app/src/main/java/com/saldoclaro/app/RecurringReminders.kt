package com.saldoclaro.app

import android.Manifest
import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.os.Build
import android.net.Uri
import android.provider.Settings
import android.util.Log
import com.saldoclaro.domain.model.SeriesOccurrence
import com.saldoclaro.domain.model.recurrenceTime
import com.saldoclaro.domain.repository.PreferencesRepository
import com.saldoclaro.domain.rules.liquidityProjection
import com.saldoclaro.domain.usecase.FinanceUseCases
import com.saldoclaro.ui.R as Strings
import java.time.LocalDate
import java.time.ZonedDateTime
import java.util.Locale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

internal object RecurringReminders {
    private const val channelId = "recurring_movements"
    private const val notificationId = 401
    private const val reviewAction = "com.saldoclaro.app.REVIEW_VARIABLE_EXPENSE"
    private const val variableTag = "variable-expense:"

    fun reviewTarget(intent: Intent): SeriesOccurrence? {
        if (intent.action != reviewAction) return null
        val segments = intent.data?.pathSegments ?: return null
        if (segments.size != 2) return null
        val ruleId = segments[0].toLongOrNull() ?: return null
        val scheduledDay = segments[1].toLongOrNull() ?: return null
        return SeriesOccurrence(ruleId, scheduledDay)
    }
    private val mutex = Mutex()

    fun needsPermission(context: Context): Boolean =
        Build.VERSION.SDK_INT >= 33 &&
            context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED

    fun enabled(context: Context): Boolean {
        val manager = context.getSystemService(NotificationManager::class.java)
        return !needsPermission(context) && manager.areNotificationsEnabled() &&
            manager.getNotificationChannel(channelId)?.importance != NotificationManager.IMPORTANCE_NONE
    }

    fun openSettings(context: Context) {
        val intent = if (context.getSystemService(NotificationManager::class.java).getNotificationChannel(channelId) == null) {
            Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
        } else {
            Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_CHANNEL_ID, channelId)
        }
        context.startActivity(intent.putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName))
    }

    suspend fun refresh(context: Context, finance: FinanceUseCases, preferences: PreferencesRepository) {
        finance.recurrences.processDue()
        sync(context, finance, preferences)
        refreshAfterChange(context, finance, preferences)
    }

    /** Brings the widget and the alerts that depend on the recorded data up to date. Call it after anything that changes them. */
    suspend fun refreshAfterChange(
        context: Context, finance: FinanceUseCases, preferences: PreferencesRepository,
    ) = mutex.withLock {
        QuickExpenseWidget.update(context, finance, preferences)
        syncLiquidity(context, finance, preferences)
        SpendingNotifications.sync(context, preferences.preferences.value, finance::loadSnapshot)
    }

    private suspend fun syncLiquidity(
        context: Context, finance: FinanceUseCases, preferences: PreferencesRepository,
    ) {
        if (!preferences.preferences.value.notifications.liquidityAlerts || !LiquidityNotifications.enabled(context)) {
            LiquidityNotifications.clear(context)
            return
        }
        val data = finance.loadSnapshot()
        val date = LocalDate.now()
        val projection = data.liquidityProjection(data.recurrence, preferences.preferences.value.monthCycle,
            date, includeHistory = false)
        LiquidityNotifications.sync(context, data.accounts, projection, preferences.preferences.value)
    }

    suspend fun sync(
        context: Context, finance: FinanceUseCases, preferences: PreferencesRepository,
    ) = mutex.withLock {
        val state = finance.recurrence.first()
        val now = ZonedDateTime.now()
        val day = now.toLocalDate().toEpochDay()
        val manager = context.getSystemService(NotificationManager::class.java)
        val alarm = context.getSystemService(AlarmManager::class.java)
        val intent = PendingIntent.getBroadcast(context, 0, Intent(context, RecurrenceAlarmReceiver::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)

        val settings = preferences.preferences.value.notifications
        val notifications = settings.recurringReminders && enabled(context)
        val upcoming = state.rules.asSequence().filter { !it.deleted && !it.finished }
            .mapNotNull { rule ->
                val scheduledDay = if (rule.paused) rule.resumeDay else rule.template.day
                scheduledDay?.let { recurrenceTime(it, rule.template.minuteOfDay, now.zone) }
            }
        val delayed = state.pending.asSequence().mapNotNull { it.reminderDay }.filter { notifications && it > day }
        val dailyCheck = sequenceOf(day + 1).filter {
            settings.liquidityAlerts && LiquidityNotifications.enabled(context) ||
                SpendingNotifications.active(context, settings)
        }
        val reminderTimes = (delayed + dailyCheck).map { recurrenceTime(it, null, now.zone) }
        val next = (upcoming + reminderTimes).minOrNull()
        alarm.cancel(intent)
        if (next != null) {
            alarm.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,
                maxOf(System.currentTimeMillis() + 1_000L, next.toInstant().toEpochMilli()), intent)
        }

        val history = context.getSharedPreferences("recurring_notifications", Context.MODE_PRIVATE)
        if (!notifications) {
            manager.activeNotifications.filter { it.id == notificationId }.forEach {
                manager.cancel(it.tag, notificationId)
            }
            history.edit().remove("notified").apply()
            return@withLock
        }
        val due = state.pending.filter { (it.reminderDay ?: it.template.day) <= day }
        val variable = due.filter { it.variableAmount }.associateBy {
            "$variableTag${it.ruleId}:${it.template.day}:${it.reminderDay}"
        }
        val fixed = due.filterNot { it.variableAmount }
        if (fixed.isEmpty()) manager.cancel(notificationId)
        val seen = history.getStringSet("notified", emptySet()).orEmpty()
        for (key in seen) {
            if (key.startsWith(variableTag) && key !in variable) {
                manager.cancel(key, notificationId)
            }
        }

        val fixedKeys = fixed.map { "${it.ruleId}:${it.template.day}:${it.reminderDay}" }
        val keys = (fixedKeys + variable.keys).toSet()
        if (keys.any { it !in seen }) {
            val language = preferences.preferences.value.language
            val localized = context.createConfigurationContext(Configuration(context.resources.configuration).apply {
                setLocale(Locale.forLanguageTag(language.tag))
            })
            val title = localized.getString(Strings.string.repeat_channel)
            manager.createNotificationChannel(NotificationChannel(channelId, title, NotificationManager.IMPORTANCE_DEFAULT))
            val openApp = Intent(context, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            if (fixedKeys.any { it !in seen }) {
                manager.notify(notificationId, notification(context, title,
                    localized.getString(Strings.string.repeat_notification_body), openApp))
            }
            variable.forEach { (key, item) ->
                if (key !in seen) {
                    val openItem = Intent(openApp).setAction(reviewAction)
                        .setData(Uri.Builder().scheme("saldoclaro").authority("pending")
                            .appendPath(item.ruleId.toString()).appendPath(item.template.day.toString()).build())
                    manager.notify(key, notificationId, notification(context, title,
                        localized.getString(Strings.string.repeat_variable_notification), openItem))
                }
            }
        }
        if (keys != seen) history.edit().putStringSet("notified", keys).apply()
    }
    private fun notification(context: Context, title: String, message: String, intent: Intent): Notification =
        Notification.Builder(context, channelId)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle(title)
            .setContentText(message)
            .setContentIntent(PendingIntent.getActivity(context, 0, intent, PendingIntent.FLAG_IMMUTABLE))
            .setAutoCancel(true)
            .build()
}

class RecurrenceAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext as SaldoClaroApplication
        val completion = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                RecurringReminders.refresh(app, app.container.finance, app.container.preferences)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                Log.w("RecurringReminders", "Could not refresh recurring movements", error)
            } finally {
                completion.finish()
            }
        }
    }
}
