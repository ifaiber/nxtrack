package com.saldoclaro.domain

import com.saldoclaro.domain.rules.AppLockSession
import com.saldoclaro.domain.rules.requiresUnlock
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppLockTest {
    private fun unlockedSession() = AppLockSession().apply {
        screenStarted()
        unlock()
    }

    private fun AppLockSession.required(now: Long, enabled: Boolean = true, canAuthenticate: Boolean = true) =
        lockRequired(enabled, canAuthenticate, now)

    @Test
    fun ruleCoversEveryCase() {
        assertFalse(requiresUnlock(false, false, null, 0))
        assertTrue(requiresUnlock(true, false, null, 0))
        assertFalse(requiresUnlock(true, true, null, 1_000_000))
        assertFalse(requiresUnlock(true, true, 1_000, 60_999))
        assertTrue(requiresUnlock(true, true, 1_000, 61_000))
    }

    @Test
    fun newProcessStaysLockedUntilUnlocked() {
        val session = AppLockSession()
        assertTrue(session.required(0))
        session.screenStarted()
        assertTrue(session.required(10))
        session.unlock()
        assertFalse(session.required(20))
    }

    @Test
    fun locksAfterOneMinuteInTheBackground() {
        val quick = unlockedSession()
        quick.screenStopped(false, 1_000)
        assertFalse(quick.required(60_999))

        val slow = unlockedSession()
        slow.screenStopped(false, 1_000)
        assertTrue(slow.required(61_000))
        slow.screenStarted()
        // Leaving again while locked must not restart the minute.
        slow.screenStopped(false, 62_000)
        assertTrue(slow.required(63_000))
    }

    @Test
    fun anotherVisibleScreenOrARecreationIsNotTheBackground() {
        val session = unlockedSession()
        session.screenStarted()
        session.screenStopped(false, 0)
        assertFalse(session.required(120_000))

        session.screenStopped(true, 120_000)
        assertFalse(session.required(240_000))
    }

    @Test
    fun aPhoneWithoutScreenLockNeverLocksTheOwnerOut() {
        val session = AppLockSession()
        assertFalse(session.required(0, canAuthenticate = false))
        assertTrue(session.required(0))
    }

    @Test
    fun disabledLockNeverAsks() {
        val session = AppLockSession()
        assertFalse(session.required(0, enabled = false))
        session.screenStarted()
        session.screenStopped(false, 0)
        assertFalse(session.required(120_000, enabled = false))
    }
}
