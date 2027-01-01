package com.saldoclaro.domain.rules

const val APP_LOCK_GRACE_MILLIS = 60_000L

/** [backgroundedAt] and [now] come from a monotonic clock; null means the app has not left the foreground. */
fun requiresUnlock(enabled: Boolean, unlocked: Boolean, backgroundedAt: Long?, now: Long): Boolean =
    enabled && (!unlocked || backgroundedAt != null && now - backgroundedAt >= APP_LOCK_GRACE_MILLIS)

/** Lock state of one app process, shared by all its screens. A new process starts locked. */
class AppLockSession {
    private var unlocked = false
    private var backgroundedAt: Long? = null
    private var visibleScreens = 0

    /**
     * Whether a screen coming to the foreground must stay locked. Without [canAuthenticate] (the phone has no screen
     * lock) nothing is locked, so that nobody loses access to their data.
     */
    fun lockRequired(enabled: Boolean, canAuthenticate: Boolean, now: Long): Boolean {
        if (canAuthenticate && requiresUnlock(enabled, unlocked, backgroundedAt, now)) {
            unlocked = false
            return true
        }
        backgroundedAt = null
        return false
    }

    fun unlock() {
        unlocked = true
        backgroundedAt = null
    }

    fun screenStarted() {
        visibleScreens++
    }

    /** The app is in the background only once no screen is visible; recreating a screen does not count. */
    fun screenStopped(changingConfigurations: Boolean, now: Long) {
        visibleScreens--
        if (visibleScreens == 0 && !changingConfigurations && unlocked) backgroundedAt = now
    }
}
