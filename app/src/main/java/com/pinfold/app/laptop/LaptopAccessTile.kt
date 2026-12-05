package com.pinfold.app.laptop

import android.content.ComponentName
import android.content.Intent
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService

class LaptopAccessTile : TileService() {
    override fun onStartListening() {
        super.onStartListening()
        updateTileState()
    }

    override fun onClick() {
        super.onClick()
        if (LaptopAccessState.running.value) {
            stopService(Intent(this, LaptopAccessService::class.java))
        } else {
            startForegroundService(Intent(this, LaptopAccessService::class.java))
        }
        updateTileState()
    }

    private fun updateTileState() {
        qsTile?.let { tile ->
            tile.state = if (LaptopAccessState.running.value) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
            tile.label = "Laptop access"
            tile.updateTile()
        }
    }

    companion object {
        fun requestRefresh(context: android.content.Context) {
            TileService.requestListeningState(context, ComponentName(context, LaptopAccessTile::class.java))
        }
    }
}
