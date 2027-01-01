package com.saldoclaro.app

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.compose.setContent
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.core.view.WindowCompat
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.saldoclaro.domain.model.SeriesOccurrence
import com.saldoclaro.ui.R as Strings

private const val REQUEST_ENABLE_APP_LOCK = 2
private const val REMINDER_RULE = "reminderRule"
private const val REMINDER_DAY = "reminderDay"

class MainActivity : ProtectedActivity() {
    private var reminder by mutableStateOf<SeriesOccurrence?>(null)

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        reminder = RecurringReminders.reviewTarget(intent)
    }

    override fun attachBaseContext(newBase: Context) = super.attachBaseContext(localizedContext(newBase))

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Saved because a reminder waits behind the lock screen, which the activity may be recreated on.
        reminder = if (savedInstanceState == null) RecurringReminders.reviewTarget(intent)
            else if (!savedInstanceState.containsKey(REMINDER_RULE)) null
            else SeriesOccurrence(savedInstanceState.getLong(REMINDER_RULE), savedInstanceState.getLong(REMINDER_DAY))
        secureWindow((application as SaldoClaroApplication).container.preferences.preferences.value.appLock)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        )
        setContent {
            val app = application as SaldoClaroApplication
            val preferences by app.container.preferences.preferences.collectAsStateWithLifecycle()
            val version = remember { packageManager.getPackageInfo(packageName, 0).versionName.orEmpty() }
            SideEffect { secureWindow(preferences.appLock) }
            LaunchedEffect(preferences.logoBackground) { updateLauncherIcon(preferences.logoBackground) }
            AppAppearance(this, preferences) { dark ->
                SideEffect {
                    WindowCompat.getInsetsController(window, window.decorView).apply {
                        isAppearanceLightStatusBars = !dark
                        isAppearanceLightNavigationBars = !dark
                    }
                }
                CompositionLocalProvider(LocalActivityResultRegistryOwner provides this@MainActivity) {
                    LockGate(preferences.logoBackground) {
                        FinanceStartup(app.container.finance, preferences.logoBackground) { data ->
                            FinanceApp(app.container, data, preferences, version, reminder, { reminder = null },
                                if (android.os.Build.VERSION.SDK_INT >= 33) { label -> requestQuickExpenseTile(label) } else null,
                                onEnableAppLock = ::requestAppLock,
                            ) { updated ->
                                val languageChanged = updated.language != preferences.language
                                app.container.preferences.update(updated)
                                if (languageChanged) recreate()
                            }
                        }
                    }
                }
            }
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        reminder?.let {
            outState.putLong(REMINDER_RULE, it.ruleId)
            outState.putLong(REMINDER_DAY, it.scheduledDay)
        }
    }

    /** The lock is only turned on after the owner proves they can open it. */
    @Suppress("DEPRECATION")
    private fun requestAppLock() {
        val intent = deviceCredentialIntent(localizedContext(this).getString(Strings.string.security_enable_title)) ?: return
        startActivityForResult(intent, REQUEST_ENABLE_APP_LOCK)
    }

    @Suppress("OVERRIDE_DEPRECATION", "DEPRECATION")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        if (requestCode != REQUEST_ENABLE_APP_LOCK) return super.onActivityResult(requestCode, resultCode, data)
        if (resultCode != RESULT_OK) return
        val repository = (application as SaldoClaroApplication).container.preferences
        unlock()
        repository.update(repository.preferences.value.copy(appLock = true))
        secureWindow(true)
    }

    /** Hides the app in the recent apps view and in screenshots; dialogs inherit the flag. */
    private fun secureWindow(secure: Boolean) {
        if (secure) window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        else window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
    }
}
