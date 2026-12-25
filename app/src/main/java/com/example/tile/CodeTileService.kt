package com.example.tile

import android.content.Intent
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.example.security.InternalLaunchActivity
import com.example.security.InternalLaunchBridge

/**
 * Tuile de réglages rapides Android permettant de lancer Code en mode vocal d'un geste.
 */
class CodeTileService : TileService() {

    override fun onStartListening() {
        super.onStartListening()
        qsTile?.apply {
            state = Tile.STATE_ACTIVE
            label = "Code"
            updateTile()
        }
    }

    override fun onClick() {
        super.onClick()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val pi = InternalLaunchBridge.buildPendingIntent(
                context = this,
                requestCode = 1003,
                action = InternalLaunchBridge.ACTION_LAUNCH_VOICE
            )
            startActivityAndCollapse(pi)
        } else {
            val intent = Intent(this, InternalLaunchActivity::class.java).apply {
                action = InternalLaunchBridge.ACTION_LAUNCH_VOICE
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            }
            @Suppress("DEPRECATION")
            startActivityAndCollapse(intent)
        }
    }
}
