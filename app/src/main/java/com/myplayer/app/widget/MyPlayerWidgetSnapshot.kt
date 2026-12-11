package com.myplayer.app.widget

import android.content.Context
import android.content.Intent

data class MyPlayerWidgetSnapshotData(
    val title: String = "MyPlayer",
    val artist: String = "Tap to play music",
    val artUri: String? = null,
    val isPlaying: Boolean = false,
    val hasTrack: Boolean = false
)

object MyPlayerWidgetSnapshot {
    const val PREFS_NAME = "myplayer_widget_state"
    private const val KEY_TITLE = "title"
    private const val KEY_ARTIST = "artist"
    private const val KEY_ART_URI = "art_uri"
    private const val KEY_IS_PLAYING = "is_playing"
    private const val KEY_HAS_TRACK = "has_track"

    const val ACTION_REFRESH_WIDGETS = "com.myplayer.app.widget.ACTION_REFRESH"

    fun load(context: Context): MyPlayerWidgetSnapshotData {
        val sp = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val hasTrack = sp.getBoolean(KEY_HAS_TRACK, false)
        return MyPlayerWidgetSnapshotData(
            title = sp.getString(KEY_TITLE, "MyPlayer").orEmpty().ifBlank { "MyPlayer" },
            artist = sp.getString(KEY_ARTIST, "Tap to play music").orEmpty().ifBlank { "Tap to play music" },
            artUri = sp.getString(KEY_ART_URI, null)?.takeIf { it.isNotBlank() },
            isPlaying = sp.getBoolean(KEY_IS_PLAYING, false),
            hasTrack = hasTrack
        )
    }

    fun update(
        context: Context,
        title: String?,
        artist: String?,
        artUri: String?,
        isPlaying: Boolean
    ) {
        val app = context.applicationContext
        val cleanTitle = title?.trim()?.takeIf { it.isNotEmpty() } ?: "MyPlayer"
        val cleanArtist = artist?.trim()?.takeIf { it.isNotEmpty() }
            ?: if (title.isNullOrBlank()) "Tap to play music" else "Unknown Artist"
        val hasTrack = !title.isNullOrBlank()
        val cleanArt = artUri?.trim()?.takeIf { it.isNotEmpty() }

        val prev = load(app)
        if (prev.title == cleanTitle &&
            prev.artist == cleanArtist &&
            prev.artUri == cleanArt &&
            prev.isPlaying == isPlaying &&
            prev.hasTrack == hasTrack
        ) {
            return
        }

        app.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit()
            .putString(KEY_TITLE, cleanTitle)
            .putString(KEY_ARTIST, cleanArtist)
            .putString(KEY_ART_URI, cleanArt)
            .putBoolean(KEY_IS_PLAYING, isPlaying)
            .putBoolean(KEY_HAS_TRACK, hasTrack)
            .apply()

        app.sendBroadcast(
            Intent(app, MyPlayerWidgetActionReceiver::class.java).apply {
                action = ACTION_REFRESH_WIDGETS
            }
        )
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.N) {
            runCatching {
                android.service.quicksettings.TileService.requestListeningState(
                    app,
                    android.content.ComponentName(
                        app,
                        com.myplayer.app.tile.MyPlayerPlaybackTileService::class.java
                    )
                )
            }
        }
    }
}
