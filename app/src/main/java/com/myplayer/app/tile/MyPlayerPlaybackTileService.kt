package com.myplayer.app.tile

import android.app.PendingIntent
import android.content.ComponentName
import android.content.Intent
import android.graphics.drawable.Icon
import android.net.Uri
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import androidx.core.content.ContextCompat
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.myplayer.app.MainActivity
import com.myplayer.app.R
import com.myplayer.app.playback.MusicService
import com.myplayer.app.widget.MyPlayerWidgetSnapshot

/**
 * Quick Settings tile for one-tap Play/Pause directly from the Android notification shade.
 */
class MyPlayerPlaybackTileService : TileService() {

    override fun onStartListening() {
        super.onStartListening()
        syncTileFromSnapshot()
    }

    override fun onClick() {
        super.onClick()
        val snap = MyPlayerWidgetSnapshot.load(this)
        if (!snap.hasTrack) {
            openAppFallback()
            return
        }

        val app = applicationContext
        val token = SessionToken(app, ComponentName(app, MusicService::class.java))
        val future = MediaController.Builder(app, token).buildAsync()
        future.addListener(
            {
                val controller = runCatching { future.get() }.getOrNull()
                try {
                    if (controller != null && controller.mediaItemCount > 0) {
                        val willPlay = !controller.isPlaying
                        if (willPlay) controller.play() else controller.pause()
                        updateTileUi(
                            title = controller.mediaMetadata.title?.toString() ?: snap.title,
                            artist = controller.mediaMetadata.artist?.toString() ?: snap.artist,
                            isPlaying = willPlay,
                            hasTrack = true
                        )
                    } else {
                        openAppFallback()
                    }
                } finally {
                    MediaController.releaseFuture(future)
                }
            },
            ContextCompat.getMainExecutor(app)
        )
    }

    private fun syncTileFromSnapshot() {
        val snap = MyPlayerWidgetSnapshot.load(this)
        updateTileUi(
            title = snap.title,
            artist = snap.artist,
            isPlaying = snap.isPlaying,
            hasTrack = snap.hasTrack
        )
    }

    private fun updateTileUi(
        title: String,
        artist: String,
        isPlaying: Boolean,
        hasTrack: Boolean
    ) {
        val tile = qsTile ?: return
        tile.label = if (hasTrack) title else "MyPlayer"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            tile.subtitle = when {
                isPlaying -> artist
                hasTrack -> "Paused • $artist"
                else -> "Tap to play"
            }
        }
        tile.icon = Icon.createWithResource(
            this,
            if (isPlaying) R.drawable.ic_widget_pause else R.drawable.ic_widget_play
        )
        tile.state = when {
            isPlaying -> Tile.STATE_ACTIVE
            hasTrack -> Tile.STATE_INACTIVE
            else -> Tile.STATE_INACTIVE
        }
        tile.updateTile()
    }

    @Suppress("DEPRECATION")
    private fun openAppFallback() {
        val intent = Intent(this, MainActivity::class.java).apply {
            action = Intent.ACTION_VIEW
            data = Uri.parse("myplayer://nowplaying")
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val pi = PendingIntent.getActivity(
                this,
                401,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            startActivityAndCollapse(pi)
        } else {
            startActivityAndCollapse(intent)
        }
    }
}
