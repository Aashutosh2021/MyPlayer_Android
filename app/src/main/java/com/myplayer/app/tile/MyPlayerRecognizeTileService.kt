package com.myplayer.app.tile

import android.app.PendingIntent
import android.content.Intent
import android.graphics.drawable.Icon
import android.net.Uri
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import android.widget.Toast
import com.myplayer.app.BuildConfig
import com.myplayer.app.MainActivity
import com.myplayer.app.R

/**
 * Quick Settings tile to launch MyPlayer's nearby Song Recognizer (debug builds) or
 * recognized-song history fallback in release builds without bypassing the release gate.
 */
class MyPlayerRecognizeTileService : TileService() {

    override fun onStartListening() {
        super.onStartListening()
        val tile = qsTile ?: return
        tile.label = "Identify Song"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            tile.subtitle = if (BuildConfig.DEBUG) "What's playing?" else "History"
        }
        tile.icon = Icon.createWithResource(this, R.drawable.ic_tile_recognize)
        tile.state = Tile.STATE_INACTIVE
        tile.updateTile()
    }

    @Suppress("DEPRECATION")
    override fun onClick() {
        super.onClick()
        val targetUri = if (BuildConfig.DEBUG) {
            "myplayer://recognize"
        } else {
            Toast.makeText(
                applicationContext,
                "Song recognizer is currently enabled in Debug builds.",
                Toast.LENGTH_SHORT
            ).show()
            "myplayer://settings/history"
        }

        val intent = Intent(this, MainActivity::class.java).apply {
            action = Intent.ACTION_VIEW
            data = Uri.parse(targetUri)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val pi = PendingIntent.getActivity(
                this,
                402,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            startActivityAndCollapse(pi)
        } else {
            startActivityAndCollapse(intent)
        }
    }
}
