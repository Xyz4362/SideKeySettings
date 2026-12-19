package com.example.aikey.service

import android.graphics.drawable.Icon
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.example.aikey.R
import com.example.aikey.data.AppPrefs

class SideKeyTileService : TileService() {
    override fun onStartListening() {
        super.onStartListening()
        updateTile()
    }

    override fun onTileAdded() {
        super.onTileAdded()
        updateTile()
    }

    override fun onClick() {
        super.onClick()
        val prefs = AppPrefs(this)
        val enable = !prefs.serviceEnabled
        prefs.serviceEnabled = enable
        if (enable) {
            AiKeyService.start(this)
        } else {
            AiKeyService.stop(this)
        }
        updateTile()
    }

    private fun updateTile() {
        val tile = qsTile ?: return
        val enabled = AppPrefs(this).serviceEnabled
        tile.state = if (enabled) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        tile.label = "侧键监听"
        tile.icon = Icon.createWithResource(this, R.drawable.ic_qs_sidekey)
        tile.updateTile()
    }
}
