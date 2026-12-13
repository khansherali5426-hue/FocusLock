package com.focuslock.app.admin

import android.app.admin.DeviceAdminReceiver

/**
 * Device admin powers lockNow() for full lockdown and, while active,
 * blocks uninstall (system-enforced) — the frustration shield: Focus
 * only removes this admin after the in-app uninstall code is entered.
 */
class FocusLockAdmin : DeviceAdminReceiver()
