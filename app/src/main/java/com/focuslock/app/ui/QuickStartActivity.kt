package com.focuslock.app.ui

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import com.focuslock.app.lockdown.Mode
import com.focuslock.app.lockdown.SessionManager
import com.focuslock.app.lockdown.Store

/**
 * Invisible trampoline used by the home-screen shortcuts and the Quick
 * Settings tile: starts the requested session with the last-used settings
 * (selected apps + duration) and finishes instantly. If a precondition is
 * missing (no apps picked yet, Shield off…), it opens the app instead so
 * the user can fix it there.
 */
class QuickStartActivity : ComponentActivity() {

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(com.focuslock.app.lockdown.LocaleHelper.wrap(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Only our own shortcuts/tile may trigger a lock (see shortcuts.xml
        // + FocusTileService): reject everything else silently.
        val fromOurs = intent?.getStringExtra("qtoken") == "focuslock-quick-v1" &&
            (intent?.action == "com.focuslock.app.QUICK_APP_LOCK" ||
                intent?.action == "com.focuslock.app.QUICK_PHONE_LOCK")
        if (!fromOurs) {
            finish()
            return
        }
        Store.init(this)
        val mode = if (intent?.getStringExtra("mode") == "FULL") {
            Mode.FULL
        } else {
            Mode.APPBLOCK
        }

        val noAppsPicked = mode == Mode.APPBLOCK && Store.blockedApps.value.isEmpty()
        if (noAppsPicked) {
            openApp()
            finish()
            return
        }

        val duration = SessionManager.lastDurationMs(applicationContext, mode)
        val blocked = if (mode == Mode.APPBLOCK) {
            Store.blockedApps.value + packageName
        } else {
            emptySet()
        }
        val error = SessionManager.start(applicationContext, mode, duration, blocked)
        if (error != null) {
            Toast.makeText(this, error, Toast.LENGTH_LONG).show()
            openApp()
        }
        finish()
    }

    private fun openApp() {
        startActivity(
            Intent(this, MainActivity::class.java).addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
            )
        )
    }
}
