package com.focuslock.app.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.focuslock.app.lockdown.SessionManager

/** Fires exactly at the session end time and releases the phone. */
class ReleaseReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        SessionManager.release(context, "alarm")
    }
}
