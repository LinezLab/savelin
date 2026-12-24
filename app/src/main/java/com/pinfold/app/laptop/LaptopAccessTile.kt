package com.pinfold.app.laptop

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService

class LaptopAccessTile : TileService() {
    override fun onStartListening() {
        super.onStartListening()
        qsTile?.let { tile ->
            tile.state = if (LaptopAccessState.running.value) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
            tile.label = "Desktop access"
            tile.updateTile()
        }
    }

    override fun onClick() {
        super.onClick()
        if (LaptopAccessState.running.value) {
            stopService(Intent(this, LaptopAccessService::class.java))
        } else {
            startForegroundService(Intent(this, LaptopAccessService::class.java))
        }
        requestUpdate(this)
    }

    companion object {
        fun requestUpdate(context: Context) {
            runCatching {
                requestListeningState(
                    context,
                    ComponentName(context, LaptopAccessTile::class.java),
                )
            }
        }
    }
}
