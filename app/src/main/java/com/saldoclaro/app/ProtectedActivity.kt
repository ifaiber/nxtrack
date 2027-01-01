package com.saldoclaro.app

import android.content.ActivityNotFoundException
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.saldoclaro.domain.model.LogoBackground
import com.saldoclaro.ui.R as Strings

private const val REQUEST_UNLOCK = 1
private const val PROMPTED = "appLockPrompted"

/** An activity that shows the user's data: it composes it only while the app lock is open. */
abstract class ProtectedActivity : ComponentActivity() {
    private val lock get() = (application as SaldoClaroApplication).container.appLock
    /** The credential screen opens by itself once; after a cancellation only the button opens it. */
    private var prompted = false
    private var contentOnScreen = false
    private val heldResults = mutableListOf<Triple<Int, Int, Intent?>>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prompted = savedInstanceState?.getBoolean(PROMPTED) ?: false
        refreshLock()
    }

    override fun onStart() {
        super.onStart()
        refreshLock()
        lock.screenStarted()
    }

    override fun onStop() {
        lock.screenStopped(isChangingConfigurations)
        super.onStop()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putBoolean(PROMPTED, prompted)
    }

    /**
     * A picker or the camera may answer after the lock closed but before the protected content left the screen. Its
     * result is held until then, so that it reaches the content composed after unlocking instead of the one leaving.
     */
    @Suppress("OVERRIDE_DEPRECATION", "DEPRECATION")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        if (requestCode == REQUEST_UNLOCK) {
            if (resultCode == RESULT_OK) unlock()
            return
        }
        refreshLock()
        if (lock.locked && contentOnScreen) heldResults += Triple(requestCode, resultCode, data)
        else super.onActivityResult(requestCode, resultCode, data)
    }

    @Suppress("DEPRECATION")
    private fun releaseResults() {
        val results = heldResults.toList()
        heldResults.clear()
        results.forEach { (requestCode, resultCode, data) -> super.onActivityResult(requestCode, resultCode, data) }
    }

    private fun refreshLock() {
        val preferences = (application as SaldoClaroApplication).container.preferences.preferences.value
        lock.refresh(this, preferences.appLock)
        if (!lock.locked) {
            prompted = false
            releaseResults()
        }
    }

    protected fun unlock() {
        prompted = false
        lock.unlock()
    }

    @Suppress("DEPRECATION")
    private fun requestUnlock() {
        prompted = true
        val intent = deviceCredentialIntent(localizedContext(this).getString(Strings.string.security_unlock))
        // Without a way to authenticate the owner must not be left out of their data.
        if (intent == null) return unlock()
        try {
            startActivityForResult(intent, REQUEST_UNLOCK)
        } catch (_: ActivityNotFoundException) {
            unlock()
        }
    }

    /**
     * Composes [content] only while unlocked. A locked screen removes it from the composition, which also closes its
     * dialogs and sheets; saveable state, such as navigation and forms, comes back after unlocking.
     */
    @Composable
    protected fun LockGate(background: LogoBackground, content: @Composable () -> Unit) {
        val saved = rememberSaveableStateHolder()
        if (lock.locked) {
            LockedScreen(background, ::requestUnlock)
            LaunchedEffect(Unit) { releaseResults() }
            LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { if (!prompted && lock.locked) requestUnlock() }
        } else {
            DisposableEffect(Unit) {
                contentOnScreen = true
                onDispose { contentOnScreen = false }
            }
            saved.SaveableStateProvider("app", content)
        }
    }
}
