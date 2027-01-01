package com.saldoclaro.app

import android.content.Context
import android.os.Bundle
import android.util.Log
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.saldoclaro.domain.model.FinanceSnapshot
import com.saldoclaro.movements.QuickExpenseForm
import com.saldoclaro.ui.FormHeader
import com.saldoclaro.ui.uiStrings
import com.saldoclaro.ui.R as Strings
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

internal class QuickExpenseActivity : ProtectedActivity() {
    override fun attachBaseContext(newBase: Context) = super.attachBaseContext(localizedContext(newBase))

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        val app = application as SaldoClaroApplication
        setContent {
            val preferences by app.container.preferences.preferences.collectAsStateWithLifecycle()
            AppAppearance(this, preferences) {
                val text = uiStrings()
                var failed by remember { mutableStateOf(false) }
                val data by produceState<FinanceSnapshot?>(null, app.container.finance) {
                    try {
                        app.container.finance.snapshot.collect { value = it }
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (_: Exception) {
                        failed = true
                    }
                }
                LockGate(preferences.logoBackground) {
                    Box(Modifier.fillMaxSize().safeDrawingPadding().imePadding(), contentAlignment = Alignment.BottomCenter) {
                        Surface(Modifier.padding(horizontal = 8.dp, vertical = 6.dp).widthIn(max = 460.dp).fillMaxWidth(),
                            shape = MaterialTheme.shapes.extraLarge, color = MaterialTheme.colorScheme.surfaceContainerHigh) {
                            val snapshot = data
                            if (snapshot == null || failed) {
                                Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                                    FormHeader(text(Strings.string.quick_expense), ::finish)
                                    if (failed) Text(text(Strings.string.load_failed), Modifier.padding(16.dp))
                                    else CircularProgressIndicator(Modifier.padding(16.dp).size(28.dp))
                                }
                            } else {
                                QuickExpenseForm(snapshot, preferences.currency, ::finish) { expense ->
                                    app.container.finance.movements.save(expense)
                                    refreshAlerts(app)
                                    Toast.makeText(this@QuickExpenseActivity, text(Strings.string.quick_expense_saved), Toast.LENGTH_SHORT).show()
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // The activity closes as soon as the expense is saved, so the work runs in the application's scope.
    private fun refreshAlerts(app: SaldoClaroApplication) {
        app.container.scope.launch {
            try {
                RecurringReminders.refreshAfterChange(app, app.container.finance, app.container.preferences)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                Log.w("SpendingNotifications", "Could not refresh alerts", error)
            }
        }
    }
}
