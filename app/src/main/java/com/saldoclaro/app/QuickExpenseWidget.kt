package com.saldoclaro.app

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.util.Log
import android.view.View
import android.widget.RemoteViews
import com.saldoclaro.domain.model.AppPreferences
import com.saldoclaro.domain.repository.PreferencesRepository
import com.saldoclaro.domain.rules.BudgetWidgetState
import com.saldoclaro.domain.rules.budgetWidgetState
import com.saldoclaro.domain.usecase.FinanceUseCases
import com.saldoclaro.ui.R as Strings
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

private const val OPEN_APP = 1
private const val LOG_EXPENSE = 2

/** Daily amount available in one budget and a button to log an expense. */
class QuickExpenseWidget : AppWidgetProvider() {
    /** Also called every hour, which is how a new day reaches the widget. */
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        val app = context.applicationContext as SaldoClaroApplication
        val completion = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                update(app, app.container.finance, app.container.preferences)
            } finally {
                completion.finish()
            }
        }
    }

    companion object {
        /** Keeps updates in order, so that an older one never puts back what the app lock has just hidden. */
        private val mutex = Mutex()

        /** Settings that change what is shown, whichever screen saves them. */
        internal fun followPreferences(app: SaldoClaroApplication) {
            app.container.scope.launch {
                app.container.preferences.preferences.distinctUntilChangedBy {
                    listOf(it.appLock, it.widgetBudgetId, it.currency, it.monthCycle, it.language, it.moneyFormat)
                }.collect { update(app, app.container.finance, app.container.preferences) }
            }
        }

        /** Does not read anything when there is no widget on the home screen. */
        internal suspend fun update(context: Context, finance: FinanceUseCases, preferences: PreferencesRepository) =
            mutex.withLock {
                withContext(Dispatchers.IO) {
                    try {
                        val app = context.applicationContext
                        val manager = AppWidgetManager.getInstance(app) ?: return@withContext
                        val ids = manager.getAppWidgetIds(ComponentName(app, QuickExpenseWidget::class.java))
                        if (ids.isEmpty()) return@withContext
                        val settings = preferences.preferences.value
                        val state = budgetWidgetState(settings, LocalDate.now(), finance::loadSnapshot)
                        manager.updateAppWidget(ids, views(app, settings, state))
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (error: Exception) {
                        Log.w("QuickExpenseWidget", "Could not update the widget", error)
                    }
                }
            }

        private fun views(context: Context, preferences: AppPreferences, state: BudgetWidgetState): RemoteViews {
            val text = localizedContext(context)
            val views = RemoteViews(context.packageName, R.layout.quick_expense_widget)
            fun show(id: Int, value: String?) {
                views.setViewVisibility(id, if (value == null) View.GONE else View.VISIBLE)
                views.setTextViewText(id, value.orEmpty())
            }
            var title = text.getString(Strings.string.copy_saldo_claro)
            var amount: String? = null
            var message: String? = null
            var excess: String? = null
            when (state) {
                BudgetWidgetState.Hidden -> message = text.getString(Strings.string.widget_hidden)
                BudgetWidgetState.NoBudget -> message = text.getString(Strings.string.widget_no_budget)
                is BudgetWidgetState.Shown -> {
                    title = state.name
                    val format = preferences.moneyFormat
                    val availability = state.availability
                    if (availability == null) {
                        val date = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)
                            .withLocale(Locale.forLanguageTag(preferences.language.tag))
                        message = text.getString(Strings.string.widget_not_started, state.start.format(date))
                    } else {
                        val estimate = availability.hasUnknownAmounts && availability.dailyMinor > 0
                        amount = text.getString(
                            if (estimate) Strings.string.widget_daily_estimate else Strings.string.widget_daily,
                            format.format(availability.dailyMinor, state.currency))
                        if (availability.hasUnknownAmounts) message = text.getString(Strings.string.widget_unknown_amounts)
                        if (availability.deficitMinor > 0) {
                            excess = text.getString(Strings.string.widget_excess,
                                format.format(availability.deficitMinor, state.currency))
                        }
                    }
                }
            }
            views.setTextViewText(R.id.widget_title, title)
            show(R.id.widget_amount, amount)
            show(R.id.widget_excess, excess)
            show(R.id.widget_message, message)
            views.setTextViewText(R.id.widget_button, text.getString(Strings.string.quick_expense))

            // Both activities ask to unlock on their own.
            val open = Intent(context, MainActivity::class.java).addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            views.setOnClickPendingIntent(R.id.widget_root,
                PendingIntent.getActivity(context, OPEN_APP, open, PendingIntent.FLAG_IMMUTABLE))
            val expense = Intent(context, QuickExpenseActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            views.setOnClickPendingIntent(R.id.widget_button,
                PendingIntent.getActivity(context, LOG_EXPENSE, expense, PendingIntent.FLAG_IMMUTABLE))
            return views
        }
    }
}
