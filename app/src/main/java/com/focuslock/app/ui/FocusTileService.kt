package com.focuslock.app.ui

import android.app.PendingIntent
import android.content.Intent
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.focuslock.app.R
import com.focuslock.app.lockdown.Mode
import com.focuslock.app.lockdown.Store

/**
 * Quick Settings tile: one tap starts App Block with the last-used apps +
 * duration (set once inside the app). Shows active while a block runs.
 */
class FocusTileService : TileService() {

    override fun onStartListening() {
        super.onStartListening()
        refresh()
    }

    override fun onTileAdded() {
        super.onTileAdded()
        refresh()
    }

    private fun refresh() {
        val tile = qsTile ?: return
        tile.label = getString(R.string.tile_label)
        tile.state = if (Store.session.value?.mode == Mode.APPBLOCK) {
            Tile.STATE_ACTIVE
        } else {
            Tile.STATE_INACTIVE
        }
        tile.updateTile()
    }

    override fun onClick() {
        super.onClick()
        val intent = Intent(this, QuickStartActivity::class.java).apply {
            action = "com.focuslock.app.QUICK_APP_LOCK"
            putExtra("mode", "APPBLOCK")
            putExtra("qtoken", "focuslock-quick-v1")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        if (Build.VERSION.SDK_INT >= 34) {
            val pi = PendingIntent.getActivity(
                this, 0, intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            startActivityAndCollapse(pi)
        } else {
            @Suppress("DEPRECATION")
            startActivityAndCollapse(intent)
        }
        refresh()
    }
}
