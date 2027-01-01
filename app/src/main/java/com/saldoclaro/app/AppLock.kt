package com.saldoclaro.app

import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import android.os.SystemClock
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.saldoclaro.domain.model.LogoBackground
import com.saldoclaro.domain.rules.AppLockSession
import com.saldoclaro.ui.SaldoLogo
import com.saldoclaro.ui.uiStrings
import com.saldoclaro.ui.R as Strings

/**
 * The system screen that asks for the fingerprint or the phone's PIN, pattern or password; null when the phone has none.
 * The API is deprecated but needs no dependency, permission or FragmentActivity and falls back to the PIN from API 26.
 */
@Suppress("DEPRECATION")
internal fun Context.deviceCredentialIntent(title: String): Intent? {
    val keyguard = getSystemService(KeyguardManager::class.java)
    return if (keyguard.isDeviceSecure) keyguard.createConfirmDeviceCredentialIntent(title, null) else null
}

internal fun Context.hasScreenLock(): Boolean = getSystemService(KeyguardManager::class.java).isDeviceSecure

/** Process-wide lock state, observable by the screens. */
internal class AppLockState {
    private val session = AppLockSession()
    var locked by mutableStateOf(false)
        private set

    fun refresh(context: Context, enabled: Boolean) {
        locked = session.lockRequired(enabled, context.hasScreenLock(), SystemClock.elapsedRealtime())
    }

    fun unlock() {
        session.unlock()
        locked = false
    }

    fun screenStarted() = session.screenStarted()

    fun screenStopped(changingConfigurations: Boolean) =
        session.screenStopped(changingConfigurations, SystemClock.elapsedRealtime())
}

@Composable
internal fun LockedScreen(background: LogoBackground, onUnlock: () -> Unit) {
    val text = uiStrings()
    Column(
        Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).safeDrawingPadding().padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        SaldoLogo(background, 84.dp)
        Text(text(Strings.string.copy_saldo_claro), color = MaterialTheme.colorScheme.onBackground,
            style = MaterialTheme.typography.headlineSmall)
        Button(onClick = onUnlock) { Text(text(Strings.string.security_unlock)) }
    }
}
