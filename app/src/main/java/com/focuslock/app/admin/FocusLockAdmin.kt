package com.focuslock.app.admin

import android.app.admin.DeviceAdminReceiver

/**
 * Registered device admin so FocusLock can call lockNow() when a full
 * lockdown starts. Holding the admin does not by itself block uninstall;
 * see the README's Device Owner section for the tier that does.
 */
class FocusLockAdmin : DeviceAdminReceiver()
