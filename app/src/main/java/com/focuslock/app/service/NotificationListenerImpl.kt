package com.focuslock.app.service

import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.focuslock.app.lockdown.Mode
import com.focuslock.app.lockdown.Store

/**
 * Silences the distraction at the source: while any session runs, every
 * notification posted by a blocked app is cancelled the moment it appears,
 * so Instagram/YouTube/etc. can neither light up the screen nor sit in the
 * shade. Notifications from other apps are left alone (they may be the
 * alarms and messages the user still needs).
 */
class NotificationListenerImpl : NotificationListenerService() {

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        val session = Store.session.value ?: return
        if (session.mode == Mode.NONE) return
        if (sbn.packageName == packageName) return
        if (sbn.packageName in session.blockedPackages) {
            try {
                cancelNotification(sbn.key)
            } catch (_: Exception) {
            }
        }
    }
}
