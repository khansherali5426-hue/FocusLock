package com.focuslock.app.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.focuslock.app.lockdown.SessionManager
import com.focuslock.app.lockdown.Store

/** Fires when the 5-minute post-lockdown icon-hide window ends. */
class ShowIconReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        Store.init(context)
        SessionManager.onPostLockHideExpired(context)
    }
}
