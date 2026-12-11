package com.myplayer.app.widget

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.service.quicksettings.TileService
import com.myplayer.app.tile.MyPlayerPlaybackTileService

data class MyPlayerWidgetSnapshotData(
    val title: String = "MyPlayer",
    val artist: String = "Tap to play music",
    val artUri: String? = null,
    val isPlaying: Boolean = false,
    val hasTrack: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val shuffleEnabled: Boolean = false,
    val repeatMode: Int = 0
)

object MyPlayerWidgetSnapshot {
    const val PREFS_NAME = "myplayer_widget_state"
    private const val KEY_TITLE = "title"
    private const val KEY_ARTIST = "artist"
    private const val KEY_ART_URI = "art_uri"
    private const val KEY_IS_PLAYING = "is_playing"
    private const val KEY_HAS_TRACK = "has_track"
    private const val KEY_POSITION_MS = "position_ms"
    private const val KEY_DURATION_MS = "duration_ms"
    private const val KEY_SHUFFLE_ENABLED = "shuffle_enabled"
    private const val KEY_REPEAT_MODE = "repeat_mode"

    const val ACTION_REFRESH_WIDGETS = "com.myplayer.app.widget.ACTION_REFRESH"

    fun load(context: Context): MyPlayerWidgetSnapshotData {
        val sp = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val hasTrack = sp.getBoolean(KEY_HAS_TRACK, false)
        return MyPlayerWidgetSnapshotData(
            title = sp.getString(KEY_TITLE, "MyPlayer").orEmpty().ifBlank { "MyPlayer" },
            artist = sp.getString(KEY_ARTIST, "Tap to play music").orEmpty().ifBlank { "Tap to play music" },
            artUri = sp.getString(KEY_ART_URI, null)?.takeIf { it.isNotBlank() },
            isPlaying = sp.getBoolean(KEY_IS_PLAYING, false),
            hasTrack = hasTrack,
            positionMs = sp.getLong(KEY_POSITION_MS, 0L).coerceAtLeast(0L),
            durationMs = sp.getLong(KEY_DURATION_MS, 0L).coerceAtLeast(0L),
            shuffleEnabled = sp.getBoolean(KEY_SHUFFLE_ENABLED, false),
            repeatMode = sp.getInt(KEY_REPEAT_MODE, 0)
        )
    }

    fun update(
        context: Context,
        title: String?,
        artist: String?,
        artUri: String?,
        isPlaying: Boolean,
        positionMs: Long = 0L,
        durationMs: Long = 0L,
        shuffleEnabled: Boolean? = null,
        repeatMode: Int? = null
    ) {
        val app = context.applicationContext
        val cleanTitle = title?.trim()?.takeIf { it.isNotEmpty() } ?: "MyPlayer"
        val cleanArtist = artist?.trim()?.takeIf { it.isNotEmpty() }
            ?: if (title.isNullOrBlank()) "Tap to play music" else "Unknown Artist"
        val hasTrack = !title.isNullOrBlank()
        val cleanArt = artUri?.trim()?.takeIf { it.isNotEmpty() }
        val safeDur = durationMs.coerceAtLeast(0L)
        val safePos = positionMs.coerceAtLeast(0L)

        val prev = load(app)
        val resolvedShuffle = shuffleEnabled ?: prev.shuffleEnabled
        val resolvedRepeat = repeatMode ?: prev.repeatMode

        if (prev.title == cleanTitle &&
            prev.artist == cleanArtist &&
            prev.artUri == cleanArt &&
            prev.isPlaying == isPlaying &&
            prev.hasTrack == hasTrack &&
            prev.durationMs == safeDur &&
            prev.shuffleEnabled == resolvedShuffle &&
            prev.repeatMode == resolvedRepeat &&
            kotlin.math.abs(prev.positionMs - safePos) < 2_000L
        ) {
            return
        }

        app.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit()
            .putString(KEY_TITLE, cleanTitle)
            .putString(KEY_ARTIST, cleanArtist)
            .putString(KEY_ART_URI, cleanArt)
            .putBoolean(KEY_IS_PLAYING, isPlaying)
            .putBoolean(KEY_HAS_TRACK, hasTrack)
            .putLong(KEY_POSITION_MS, safePos)
            .putLong(KEY_DURATION_MS, safeDur)
            .putBoolean(KEY_SHUFFLE_ENABLED, resolvedShuffle)
            .putInt(KEY_REPEAT_MODE, resolvedRepeat)
            .apply()

        app.sendBroadcast(
            Intent(app, MyPlayerWidgetActionReceiver::class.java).apply {
                action = ACTION_REFRESH_WIDGETS
            }
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            runCatching {
                TileService.requestListeningState(
                    app,
                    ComponentName(app, MyPlayerPlaybackTileService::class.java)
                )
            }
        }
    }

    fun formatTime(ms: Long): String {
        val totalSeconds = (ms / 1000L).coerceAtLeast(0L)
        return "%d:%02d".format(totalSeconds / 60L, totalSeconds % 60L)
    }

    fun progressThousandths(positionMs: Long, durationMs: Long): Int {
        if (durationMs <= 0L) return 0
        return ((positionMs.coerceIn(0L, durationMs) * 1000L) / durationMs).toInt()
    }
}
