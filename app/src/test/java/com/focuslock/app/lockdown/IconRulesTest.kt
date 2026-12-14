package com.focuslock.app.lockdown

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Regression tests for the own-icon rules.
 *
 * These encode the two field reports that v1.26 fixes:
 *  1. during a session the icon stayed visible, and
 *  2. after a full lockdown finished it did not stay hidden for 5 minutes.
 */
class IconRulesTest {

    private val t0 = 1_700_000_000_000L
    private val fiveMin = 5L * 60_000L

    // ------------------------------------------------------------ mustHide

    @Test
    fun `live session always hides the icon`() {
        assertTrue(IconRules.mustHide(hasLiveSession = true, postLockUntil = 0L, nowWall = t0))
    }

    @Test
    fun `post lock window keeps the icon hidden`() {
        assertTrue(
            IconRules.mustHide(
                hasLiveSession = false,
                postLockUntil = t0 + fiveMin,
                nowWall = t0
            )
        )
    }

    @Test
    fun `icon is visible once the window is over`() {
        assertFalse(
            IconRules.mustHide(
                hasLiveSession = false,
                postLockUntil = t0,
                nowWall = t0
            )
        )
    }

    @Test
    fun `no session and no window means visible`() {
        assertFalse(IconRules.mustHide(false, 0L, t0))
    }

    // -------------------------------------------------- windowEndOnRelease

    @Test
    fun `full lockdown opens a fresh five minute window`() {
        assertEquals(
            t0 + fiveMin,
            IconRules.windowEndOnRelease(Mode.FULL, "ticker", nowWall = t0, runningWindowUntil = 0L)
        )
    }

    @Test
    fun `full lockdown re-opens the window even if one was running`() {
        assertEquals(
            t0 + fiveMin,
            IconRules.windowEndOnRelease(
                Mode.FULL, "alarm", nowWall = t0, runningWindowUntil = t0 + 60_000L
            )
        )
    }

    @Test
    fun `app block keeps a running window instead of cutting it short`() {
        assertEquals(
            t0 + 120_000L,
            IconRules.windowEndOnRelease(
                Mode.APPBLOCK, "ticker", nowWall = t0, runningWindowUntil = t0 + 120_000L
            )
        )
    }

    @Test
    fun `app block without a running window shows the icon`() {
        assertEquals(
            0L,
            IconRules.windowEndOnRelease(Mode.APPBLOCK, "ticker", nowWall = t0, runningWindowUntil = 0L)
        )
    }

    @Test
    fun `app block does not revive an expired window`() {
        assertEquals(
            0L,
            IconRules.windowEndOnRelease(
                Mode.APPBLOCK, "expired", nowWall = t0, runningWindowUntil = t0 - 1L
            )
        )
    }

    @Test
    fun `manual exits hide nothing`() {
        assertEquals(
            0L,
            IconRules.windowEndOnRelease(Mode.FULL, IconRules.REASON_UNINSTALL, t0, t0 + fiveMin)
        )
        assertEquals(
            0L,
            IconRules.windowEndOnRelease(Mode.FULL, IconRules.REASON_VOICE_RESCUE, t0, t0 + fiveMin)
        )
    }

    // ------------------------------------------------------ windowAction

    @Test
    fun `alarm fired early re-arms for the rest of the window`() {
        assertEquals(
            IconRules.WindowAction.REARM,
            IconRules.windowAction(
                hasLiveSession = false,
                postLockUntil = t0 + 90_000L,
                nowWall = t0
            )
        )
    }

    @Test
    fun `alarm fired on time ends the window`() {
        assertEquals(
            IconRules.WindowAction.EXPIRE,
            IconRules.windowAction(false, t0 + 90_000L, t0 + 90_000L)
        )
    }

    @Test
    fun `late alarm still ends the window`() {
        assertEquals(
            IconRules.WindowAction.EXPIRE,
            IconRules.windowAction(false, t0 + 90_000L, t0 + 10 * fiveMin)
        )
    }

    @Test
    fun `a new session owns the icon when the old window expires`() {
        assertEquals(
            IconRules.WindowAction.EXPIRE,
            IconRules.windowAction(
                hasLiveSession = true,
                postLockUntil = t0 + 90_000L,
                nowWall = t0
            )
        )
    }

    @Test
    fun `post lock window is exactly five minutes`() {
        assertEquals(fiveMin, IconRules.POST_LOCK_HIDE_MS)
    }
}
