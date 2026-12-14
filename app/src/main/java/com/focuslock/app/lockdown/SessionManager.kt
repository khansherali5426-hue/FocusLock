package com.focuslock.app.lockdown

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.SystemClock
import android.provider.Settings
import android.telecom.TelecomManager
import android.widget.Toast
import androidx.core.content.ContextCompat
import com.focuslock.app.FocusLockApp
import com.focuslock.app.receiver.ReleaseReceiver
import com.focuslock.app.service.LockdownService
import com.focuslock.app.ui.LockActivity
import com.focuslock.app.R

/**
 * Starts, sustains and releases lockdown sessions.
 *
 * Every entry point (UI, alarm, boot, foreground service) funnels through
 * here, and every method is idempotent: calling [ensureEngaged] twice or from
 * three different components is harmless. The timer itself is an absolute
 * end timestamp plus an exact alarm, never a decrementing counter, so a
 * killed process or a reboot cannot lose it.
 */
object SessionManager {

    private const val ALARM_REQUEST = 1001
    private const val SHOW_ICON_REQUEST = 1002
    private const val POST_LOCK_HIDE_MS = 5L * 60_000L
    private const val MIN_WHITELIST = 1

    val requiredWhitelistSize: Int get() = MIN_WHITELIST

    fun whitelistReady(): Boolean = Store.whitelist.value.size >= MIN_WHITELIST

    // ---------------------------------------------------------------- start

    /**
     * Starts a session. Returns null on success, or a user-facing error
     * message when the preconditions are not met.
     */
    fun start(context: Context, mode: Mode, durationMs: Long, blockedPackages: Set<String>): String? {
        if (Store.session.value != null) return context.getString(R.string.err_session_running)
        if (durationMs <= 0) return context.getString(R.string.err_duration_zero)
        if (mode == Mode.FULL && !whitelistReady()) {
            return context.getString(R.string.err_whitelist_min, MIN_WHITELIST)
        }
        // "Enabled" in Accessibility settings is not enough: after an app
        // update the system keeps the toggle on but never (re)starts the
        // service. Without it the touch overlay and key filter do not exist,
        // so refuse to start rather than pretend to lock.
        if (!isShieldAlive(context)) {
            return context.getString(R.string.err_shield_dead)
        }

        val nowWall = System.currentTimeMillis()
        val session = Session(
            mode = mode,
            startWall = nowWall,
            endWall = nowWall + durationMs,
            startElapsed = SystemClock.elapsedRealtime(),
            durationMs = durationMs,
            blockedPackages = if (mode == Mode.APPBLOCK) blockedPackages else emptySet()
        )
        Store.saveSession(session)
        saveLastDuration(context, session.mode, session.durationMs)
        hideBlockedApps(context, session)
        hideOwnLauncherIcon(context)
        scheduleRelease(context, session.endWall)
        try {
            ContextCompat.startForegroundService(
                context, Intent(context, LockdownService::class.java)
            )
        } catch (t: Throwable) {
            // e.g. background-FGS restriction: the exact alarm still releases
            // on time, and the shield overlay still blocks — but never crash
            // the app on the user's lock tap.
            FocusLockApp.logError("startForegroundService", t)
        }

        if (mode == Mode.FULL) {
            // Launch the lockdown screen straight from this foreground
            // activity, in its own fresh task. Deliberately NO lockNow()
            // here: locking the screen in the same beat used to race the
            // activity launch on some OEMs and the lockdown screen never
            // appeared. The screen itself is the barrier; keyguard adds
            // nothing against the owner of the phone (biometrics bypass it).
            try {
                context.startActivity(
                    Intent(context, LockActivity::class.java).addFlags(
                        Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
                    )
                )
            } catch (t: Throwable) {
                // If the screen cannot be shown, the shield overlay + key
                // filter still hold the phone. Log it, never crash.
                FocusLockApp.logError("launch LockActivity", t)
            }
        }
        runCatching {
            Toast.makeText(
                context,
                context.getString(
                    if (mode == Mode.FULL) R.string.started_full else R.string.started_block
                ),
                Toast.LENGTH_SHORT
            ).show()
        }
        return null
    }

    // --------------------------------------------------------------- release

    /** Last-used duration per mode, for outside-the-app quick starts. */
    fun lastDurationMs(context: Context, mode: Mode): Long {
        val key = if (mode == Mode.FULL) "last_full_ms" else "last_block_ms"
        val saved = context.getSharedPreferences(Store.PREFS, Context.MODE_PRIVATE)
            .getLong(key, 0L)
        if (saved > 0) return saved
        return if (mode == Mode.FULL) 30L * 60_000L else 60L * 60_000L
    }

    private fun saveLastDuration(context: Context, mode: Mode, durationMs: Long) {
        val key = if (mode == Mode.FULL) "last_full_ms" else "last_block_ms"
        context.getSharedPreferences(Store.PREFS, Context.MODE_PRIVATE)
            .edit().putLong(key, durationMs).apply()
    }

    /** Fired by ShowIconReceiver when the post-lock hide window ends. */
    fun onPostLockHideExpired(context: Context) {
        Store.clearPostLockHide()
        showOwnLauncherIcon(context)
    }

    /** Re-arms the hide window after a reboot (alarms don't survive reboot). */
    fun reschedulePostLockHide(context: Context) {
        if (!Store.isPostLockHidden()) return
        hideOwnLauncherIcon(context)
        scheduleShowIcon(context, Store.postLockHideUntil.value)
    }

    private fun scheduleShowIcon(context: Context, atMs: Long) {
        val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val pi = PendingIntent.getBroadcast(
            context,
            SHOW_ICON_REQUEST,
            Intent(context, com.focuslock.app.receiver.ShowIconReceiver::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        try {
            am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, atMs, pi)
        } catch (_: SecurityException) {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, atMs, pi)
        } catch (_: Exception) {
        }
    }

    /** Ends the running session: alarm cancelled, services stopped, history recorded. */
    fun release(context: Context, reason: String) {
        val session = Store.session.value ?: return
        val heldMs = (System.currentTimeMillis() - session.startWall).coerceAtLeast(0L)

        Store.clearSession()
        // Impulse window: a naturally-finished FULL lockdown keeps Focus's
        // own icon hidden for 5 more minutes (frustration peak — the moment
        // a user would impulsively uninstall). Manual exits (in-app code
        // uninstall, voice rescue) skip the hide.
        val hideAfter = session.mode == Mode.FULL &&
            reason != "uninstall" && reason != "voice-rescue"
        if (hideAfter) {
            val until = System.currentTimeMillis() + POST_LOCK_HIDE_MS
            Store.setPostLockHideUntil(until)
            hideOwnLauncherIcon(context)
            scheduleShowIcon(context, until)
        } else {
            showOwnLauncherIcon(context)
        }
        cancelRelease(context)
        context.stopService(Intent(context, LockdownService::class.java))
        Store.addHistory(
            HistoryEntry(
                mode = session.mode.name,
                durationMs = session.durationMs,
                heldMs = heldMs,
                endedAt = System.currentTimeMillis()
            )
        )
        restoreHiddenApps(context, session)
    }

    /**
     * Re-asserts everything a session needs. Safe to call any number of times
     * from any component: it either re-engages a live session, releases an
     * expired one, or does nothing.
     */
    fun ensureEngaged(context: Context) {
        val session = Store.session.value ?: return
        if (Store.remainingMs(session) <= 0L) {
            release(context, "expired")
            return
        }
        scheduleRelease(context, session.endWall)
        hideBlockedApps(context, session)
        hideOwnLauncherIcon(context)
        try {
            ContextCompat.startForegroundService(
                context, Intent(context, LockdownService::class.java)
            )
        } catch (t: Throwable) {
            // Called from background contexts too (boot receiver, shield
            // service): a denied FGS start must never crash the caller.
            FocusLockApp.logError("ensureEngaged-FGS", t)
        }
        if (session.mode == Mode.FULL) reassertLockScreen(context)
    }

    /**
     * Puts the screen lock and the lockdown screen back on top without
     * touching the foreground service (safe to call from inside it).
     */
    fun reassertLockScreen(context: Context) {
        try {
            context.startActivity(
                Intent(context, LockActivity::class.java).addFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
                )
            )
        } catch (_: Exception) {
        }
    }

    // ------------------------------------------------------------- internals

    private fun scheduleRelease(context: Context, endWall: Long) {
        val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val pi = PendingIntent.getBroadcast(
            context,
            ALARM_REQUEST,
            Intent(context, ReleaseReceiver::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        try {
            am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, endWall, pi)
        } catch (_: SecurityException) {
            // Exact alarms can be denied on Android 14+: fall back to an
            // inexact alarm. The foreground service ticker double-checks the
            // end time every second, so release still happens on time.
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, endWall, pi)
        }
    }

    private fun cancelRelease(context: Context) {
        val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val pi = PendingIntent.getBroadcast(
            context,
            ALARM_REQUEST,
            Intent(context, ReleaseReceiver::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        am.cancel(pi)
    }

    /** Device Owner tier: genuinely hide the blocked apps while the session runs. */
    fun isDeviceOwner(context: Context): Boolean = try {
        val dpm = context.getSystemService(Context.DEVICE_POLICY_SERVICE)
            as android.app.admin.DevicePolicyManager
        dpm.isDeviceOwnerApp(context.packageName)
    } catch (_: Exception) {
        false
    }

    /**
     * Hides FocusLock's own launcher icon for the whole session. An app may
     * disable its *own* components, so this is the one drawer icon a normal
     * install can genuinely remove (other apps' icons need Device Owner).
     * DONT_KILL_APP: the running instance, foreground service and release
     * alarm keep working; release re-enables the icon when time is up.
     */
    fun hideOwnLauncherIcon(context: Context) {
        val component = ComponentName(
            context, com.focuslock.app.ui.MainActivity::class.java
        )
        val pm = context.packageManager
        try {
            pm.setComponentEnabledSetting(
                component,
                PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                PackageManager.DONT_KILL_APP
            )
        } catch (t: Throwable) {
            FocusLockApp.logError("hideOwnLauncherIcon", t)
        }
        var state = currentIconState(pm, component)
        if (state != PackageManager.COMPONENT_ENABLED_STATE_DISABLED &&
            state != PackageManager.COMPONENT_ENABLED_STATE_DISABLED_USER
        ) {
            // Some OEM package managers silently ignore the first call —
            // retry as DISABLED_USER, then verify again for the log.
            try {
                pm.setComponentEnabledSetting(
                    component,
                    PackageManager.COMPONENT_ENABLED_STATE_DISABLED_USER,
                    PackageManager.DONT_KILL_APP
                )
            } catch (t: Throwable) {
                FocusLockApp.logError("hideOwnLauncherIcon-retry", t)
            }
            state = currentIconState(pm, component)
        }
        FocusLockApp.logInfo("hideOwnLauncherIcon result=$state")
        // Prod launchers that cache icons (notably ColorOS): ask them to
        // drop the home-screen shortcut. Harmless where unsupported.
        try {
            val homeIntent = Intent(Intent.ACTION_MAIN)
                .addCategory(Intent.CATEGORY_LAUNCHER)
                .setComponent(component)
            context.sendBroadcast(
                Intent("com.android.launcher.action.UNINSTALL_SHORTCUT").apply {
                    putExtra(
                        Intent.EXTRA_SHORTCUT_NAME,
                        context.getString(com.focuslock.app.R.string.app_name)
                    )
                    putExtra(Intent.EXTRA_SHORTCUT_INTENT, homeIntent)
                }
            )
        } catch (_: Exception) {
        }
    }

    /** Brings FocusLock's launcher icon back (release / no-session state). */
    fun showOwnLauncherIcon(context: Context) {
        val component = ComponentName(
            context, com.focuslock.app.ui.MainActivity::class.java
        )
        val pm = context.packageManager
        if (!ownIconHidden(context)) return
        try {
            pm.setComponentEnabledSetting(
                component,
                PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
                PackageManager.DONT_KILL_APP
            )
        } catch (t: Throwable) {
            FocusLockApp.logError("showOwnLauncherIcon", t)
        }
        FocusLockApp.logInfo(
            "showOwnLauncherIcon result=${currentIconState(pm, component)}"
        )
    }

    /** True when the launcher component is currently disabled (hidden). */
    fun ownIconHidden(context: Context): Boolean {
        val state = currentIconState(
            context.packageManager,
            ComponentName(context, com.focuslock.app.ui.MainActivity::class.java)
        )
        return state == PackageManager.COMPONENT_ENABLED_STATE_DISABLED ||
            state == PackageManager.COMPONENT_ENABLED_STATE_DISABLED_USER
    }

    private fun currentIconState(
        pm: PackageManager,
        component: ComponentName
    ): Int = try {
        pm.getComponentEnabledSetting(component)
    } catch (_: Exception) {
        PackageManager.COMPONENT_ENABLED_STATE_DEFAULT
    }

    /** Device Owner tier: physically hide blocked apps (icons disappear). */
    private fun hideBlockedApps(context: Context, session: Session) {
        if (session.mode != Mode.APPBLOCK || session.blockedPackages.isEmpty()) return
        if (!isDeviceOwner(context)) return
        try {
            val dpm = context.getSystemService(Context.DEVICE_POLICY_SERVICE)
                as android.app.admin.DevicePolicyManager
            try {
                dpm.setUninstallBlocked(null, context.packageName, true)
            } catch (_: Exception) {
            }
            session.blockedPackages.forEach { pkg ->
                try {
                    if (!dpm.isApplicationHidden(null, pkg)) {
                        dpm.setApplicationHidden(null, pkg, true)
                    }
                } catch (_: Exception) {
                }
            }
        } catch (_: Exception) {
        }
    }

    private fun restoreHiddenApps(context: Context, session: Session) {
        if (session.blockedPackages.isEmpty() || !isDeviceOwner(context)) return
        try {
            val dpm = context.getSystemService(Context.DEVICE_POLICY_SERVICE)
                as android.app.admin.DevicePolicyManager
            try {
                dpm.setUninstallBlocked(null, context.packageName, false)
            } catch (_: Exception) {
            }
            session.blockedPackages.forEach { pkg ->
                try {
                    if (dpm.isApplicationHidden(null, pkg)) dpm.setApplicationHidden(null, pkg, false)
                } catch (_: Exception) {
                }
            }
        } catch (_: Exception) {
        }
    }

    // ----------------------------------------------------------- helpers

    /** True when the Shield accessibility service is enabled for this app. */
    fun isShieldEnabled(context: Context): Boolean {
        val expected = ComponentName(context, com.focuslock.app.service.ShieldAccessibilityService::class.java)
            .flattenToString()
        val enabled = Settings.Secure.getString(
            context.contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
        ) ?: return false
        return enabled.split(':').any { it.equals(expected, ignoreCase = true) }
    }

    /**
     * True when the shield is not just enabled but *connected in this
     * process right now* (its heartbeat is fresh). Enabled-but-dead is the
     * state the system leaves behind after an app update, and it is exactly
     * the state where nothing gets blocked.
     */
    fun isShieldAlive(context: Context): Boolean {
        val seen = Store.shieldSeenAt.value
        if (seen <= 0L) return false
        return System.currentTimeMillis() - seen < 15_000L
    }

    /** True when this Android version can grant the call-screening role. */
    fun isCallScreeningAvailable(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return false
        return try {
            val rm = context.getSystemService(android.app.role.RoleManager::class.java)
            rm.isRoleAvailable(android.app.role.RoleManager.ROLE_CALL_SCREENING)
        } catch (_: Exception) {
            false
        }
    }

    fun isCallScreeningHeld(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return false
        return try {
            val rm = context.getSystemService(android.app.role.RoleManager::class.java)
            rm.isRoleHeld(android.app.role.RoleManager.ROLE_CALL_SCREENING)
        } catch (_: Exception) {
            false
        }
    }

    /** Telecom is present and a screen lock is configured (informational). */
    fun hasTelecom(context: Context): Boolean = try {
        context.getSystemService(TelecomManager::class.java) != null
    } catch (_: Exception) {
        false
    }
}
