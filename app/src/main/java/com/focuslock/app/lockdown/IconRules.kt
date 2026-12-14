package com.focuslock.app.lockdown

/**
 * Pure rules for Focus's own launcher icon, kept free of Android APIs so they
 * can be unit tested without a device.
 *
 * Why this exists: the icon is the one component a normal (non-Device-Owner)
 * install can genuinely disable. Getting it wrong is user-visible in two
 * directions — the icon stays in the drawer during a session (block feels
 * fake), or it never comes back after a session (the app "disappears").
 */
internal object IconRules {

    /** How long the icon stays hidden after a FULL lockdown finishes. */
    const val POST_LOCK_HIDE_MS: Long = 5L * 60_000L

    /** Release reasons that must NOT open the impulse-hide window. */
    const val REASON_UNINSTALL = "uninstall"
    const val REASON_VOICE_RESCUE = "voice-rescue"

    /**
     * True while the drawer entry must be disabled: a live session always
     * hides it, and after a FULL lockdown the 5-minute window keeps it hidden.
     */
    fun mustHide(hasLiveSession: Boolean, postLockUntil: Long, nowWall: Long): Boolean =
        hasLiveSession || postLockUntil > nowWall

    /**
     * Timestamp the post-lock window should end at when a session is released.
     *
     * - a FULL lockdown opens a fresh 5-minute window (impulse peak: the
     *   moment the user would uninstall);
     * - an app block never opens one, but it must not cut short a window that
     *   is still running (start a 2-minute block right after a phone lock and
     *   the remaining minutes stay hidden);
     * - manual exits (the in-app uninstall gate) hide nothing.
     *
     * Returns 0 when the icon should be visible right away.
     */
    fun windowEndOnRelease(
        mode: Mode,
        reason: String,
        nowWall: Long,
        runningWindowUntil: Long
    ): Long {
        if (reason == REASON_UNINSTALL || reason == REASON_VOICE_RESCUE) return 0L
        if (mode == Mode.FULL) return nowWall + POST_LOCK_HIDE_MS
        return if (runningWindowUntil > nowWall) runningWindowUntil else 0L
    }

    enum class WindowAction {
        /** Alarm/heartbeat fired early: re-arm for the rest of the window. */
        REARM,

        /** Window is over (or a session owns the icon again): stop holding. */
        EXPIRE
    }

    /**
     * What the 5-minute alarm — or the accessibility-service heartbeat acting
     * as its backup — should do when it fires.
     */
    fun windowAction(
        hasLiveSession: Boolean,
        postLockUntil: Long,
        nowWall: Long
    ): WindowAction =
        if (!hasLiveSession && postLockUntil > 0L && nowWall < postLockUntil) {
            WindowAction.REARM
        } else {
            WindowAction.EXPIRE
        }
}
