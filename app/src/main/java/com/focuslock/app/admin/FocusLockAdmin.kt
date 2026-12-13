package com.focuslock.app.admin

import android.app.admin.DeviceAdminReceiver

/**
 * Device admin powers lockNow() for full lockdown. While active it also
 * blocks uninstall (system-enforced) until deactivated in system Settings;
 * Android always allows that deactivation — no warning is added by design.
 */
class FocusLockAdmin : DeviceAdminReceiver()
