package com.focuslock.app.admin

import android.app.admin.DeviceAdminReceiver
import android.content.Context
import android.content.Intent
import com.focuslock.app.R

/**
 * Device admin powers lockNow() for full lockdown and, while active,
 * blocks uninstall (system-enforced) — the frustration shield: Focus
 * only removes this admin after the in-app uninstall code is entered.
 * Deactivation shows a warning first (onDisableRequested below).
 */
class FocusLockAdmin : DeviceAdminReceiver() {

    override fun onDisableRequested(
        context: Context,
        intent: Intent
    ): CharSequence =
        context.getString(R.string.admin_disable_warning)
}
