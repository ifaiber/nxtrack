package com.saldoclaro.app

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.compose.setContent
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.core.view.WindowCompat
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.saldoclaro.domain.model.SeriesOccurrence

class MainActivity : ComponentActivity() {
    private var reminder by mutableStateOf<SeriesOccurrence?>(null)

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        reminder = RecurringReminders.reviewTarget(intent)
    }

    override fun attachBaseContext(newBase: Context) = super.attachBaseContext(localizedContext(newBase))

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) reminder = RecurringReminders.reviewTarget(intent)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        )
        setContent {
            val app = application as SaldoClaroApplication
            val preferences by app.container.preferences.preferences.collectAsStateWithLifecycle()
            val version = remember { packageManager.getPackageInfo(packageName, 0).versionName.orEmpty() }
            LaunchedEffect(preferences.logoBackground) { updateLauncherIcon(preferences.logoBackground) }
            AppAppearance(this, preferences) { dark ->
                SideEffect {
                    WindowCompat.getInsetsController(window, window.decorView).apply {
                        isAppearanceLightStatusBars = !dark
                        isAppearanceLightNavigationBars = !dark
                    }
                }
                CompositionLocalProvider(LocalActivityResultRegistryOwner provides this@MainActivity) {
                    FinanceStartup(app.container.finance, preferences.logoBackground) { data ->
                        FinanceApp(app.container, data, preferences, version, reminder, { reminder = null },
                            if (android.os.Build.VERSION.SDK_INT >= 33) { label -> requestQuickExpenseTile(label) } else null,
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
