package com.myplayer.app.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.widget.RemoteViews
import androidx.media3.common.Player
import com.myplayer.app.MainActivity
import com.myplayer.app.R
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Shared AppWidgetProvider logic for MyPlayer's 4x1 Compact, 2x2 Square, and 4x2 Wide widgets.
 * Renders album-art-adaptive blurred cards, dynamic accent circular transport controls,
 * and circular/linear playback progress indicators.
 */
abstract class BaseMyPlayerWidgetProvider : AppWidgetProvider() {

    enum class WidgetStyle {
        PILL_4X1,
        SQUARE_2X2,
        WIDE_4X2
    }

    protected abstract val layoutResId: Int
    protected abstract val widgetStyle: WidgetStyle

    companion object {
        private val widgetErrorHandler = CoroutineExceptionHandler { _, _ -> }
        private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO + widgetErrorHandler)
    }

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        val app = context.applicationContext
        val snapshot = MyPlayerWidgetSnapshot.load(app)
        val cachedRaw = MyPlayerWidgetArtworkLoader.getCachedRaw(snapshot.artUri)

        appWidgetIds.forEach { widgetId ->
            val views = buildViews(app, widgetId, snapshot, cachedRaw)
            appWidgetManager.updateAppWidget(widgetId, views)
        }

        val artUri = snapshot.artUri
        if (cachedRaw == null && !artUri.isNullOrBlank()) {
            // goAsync() returns null when onUpdate() is invoked directly (e.g. via refreshAllWidgets)
            // outside an active system BroadcastReceiver dispatch.
            val pendingResult: PendingResult? = runCatching { goAsync() }.getOrNull()
            scope.launch {
                try {
                    val fetchedRaw = MyPlayerWidgetArtworkLoader.loadRaw(app, artUri)
                    if (fetchedRaw != null) {
                        val latest = MyPlayerWidgetSnapshot.load(app)
                        if (latest.artUri == artUri) {
                            appWidgetIds.forEach { widgetId ->
                                val views = buildViews(app, widgetId, latest, fetchedRaw)
                                appWidgetManager.updateAppWidget(widgetId, views)
                            }
                        }
                    }
                } catch (_: Throwable) {
                    // Never let background widget artwork refresh crash the player process.
                } finally {
                    runCatching { pendingResult?.finish() }
                }
            }
        }
    }

    private fun buildViews(
        context: Context,
        widgetId: Int,
        snapshot: MyPlayerWidgetSnapshotData,
        rawArt: Bitmap?
    ): RemoteViews {
        val views = RemoteViews(context.packageName, layoutResId)
        val density = context.resources.displayMetrics.density.coerceIn(1f, 3.5f)
        val accent = MyPlayerWidgetStyleRenderer.extractAccentColor(rawArt)
        val progressFraction = if (snapshot.durationMs > 0L) {
            (snapshot.positionMs.toFloat() / snapshot.durationMs.toFloat()).coerceIn(0f, 1f)
        } else {
            0f
        }

        // Clear static picker-preview circular backgrounds before applying dynamic accent bitmaps
        views.setInt(R.id.widget_btn_prev, "setBackgroundResource", 0)
        views.setInt(R.id.widget_btn_play_pause, "setBackgroundResource", 0)
        views.setInt(R.id.widget_btn_next, "setBackgroundResource", 0)

        // Track title (accent-tinted) & artist
        views.setTextViewText(R.id.widget_title, snapshot.title)
        views.setTextColor(R.id.widget_title, accent)
        views.setTextViewText(R.id.widget_artist, snapshot.artist)

        val playIcon = if (snapshot.isPlaying) {
            MyPlayerWidgetStyleRenderer.TransportIcon.PAUSE
        } else {
            MyPlayerWidgetStyleRenderer.TransportIcon.PLAY
        }

        when (widgetStyle) {
            WidgetStyle.SQUARE_2X2 -> {
                val bgBmp = MyPlayerWidgetStyleRenderer.renderCardBackground(
                    source = rawArt,
                    widthPx = 280,
                    heightPx = 280,
                    cornerRadiusPx = 30f,
                    accentColor = accent,
                    blurLevel = 1
                )
                views.setImageViewBitmap(R.id.widget_bg, bgBmp)

                val smallBtnPx = (34f * density).toInt().coerceIn(56, 112)
                val playBtnPx = (54f * density).toInt().coerceIn(88, 168)
                views.setImageViewBitmap(
                    R.id.widget_btn_prev,
                    MyPlayerWidgetStyleRenderer.renderCircleTransportButton(
                        smallBtnPx, accent, MyPlayerWidgetStyleRenderer.TransportIcon.PREV
                    )
                )
                views.setImageViewBitmap(
                    R.id.widget_btn_play_pause,
                    MyPlayerWidgetStyleRenderer.renderCircleTransportButton(
                        playBtnPx, accent, playIcon, progressRingFraction = progressFraction
                    )
                )
                views.setImageViewBitmap(
                    R.id.widget_btn_next,
                    MyPlayerWidgetStyleRenderer.renderCircleTransportButton(
                        smallBtnPx, accent, MyPlayerWidgetStyleRenderer.TransportIcon.NEXT
                    )
                )

                bindRepeatAndShuffle(context, views, widgetId, snapshot, accent, (24f * density).toInt())

                views.setImageViewBitmap(
                    R.id.widget_progress_bar,
                    MyPlayerWidgetStyleRenderer.renderLinearProgressBar(
                        widthPx = 240,
                        heightPx = 10,
                        progressFraction = progressFraction,
                        accentColor = accent
                    )
                )
            }

            WidgetStyle.WIDE_4X2 -> {
                val bgBmp = MyPlayerWidgetStyleRenderer.renderCardBackground(
                    source = rawArt,
                    widthPx = 360,
                    heightPx = 210,
                    cornerRadiusPx = 28f,
                    accentColor = accent,
                    blurLevel = 2
                )
                views.setImageViewBitmap(R.id.widget_bg, bgBmp)

                val artRingPx = (86f * density).toInt().coerceIn(130, 220)
                views.setImageViewBitmap(
                    R.id.widget_art,
                    MyPlayerWidgetStyleRenderer.renderCircularArtWithProgress(
                        source = rawArt,
                        sizePx = artRingPx,
                        progressFraction = progressFraction,
                        accentColor = accent
                    )
                )

                val playBtnPx = (44f * density).toInt().coerceIn(72, 140)
                val smallBtnPx = (34f * density).toInt().coerceIn(56, 112)
                views.setImageViewBitmap(
                    R.id.widget_btn_play_pause,
                    MyPlayerWidgetStyleRenderer.renderCircleTransportButton(playBtnPx, accent, playIcon)
                )
                views.setImageViewBitmap(
                    R.id.widget_btn_prev,
                    MyPlayerWidgetStyleRenderer.renderCircleTransportButton(
                        smallBtnPx, accent, MyPlayerWidgetStyleRenderer.TransportIcon.PREV
                    )
                )
                views.setImageViewBitmap(
                    R.id.widget_btn_next,
                    MyPlayerWidgetStyleRenderer.renderCircleTransportButton(
                        smallBtnPx, accent, MyPlayerWidgetStyleRenderer.TransportIcon.NEXT
                    )
                )

                bindRepeatAndShuffle(context, views, widgetId, snapshot, accent, (28f * density).toInt())
            }

            WidgetStyle.PILL_4X1 -> {
                val bgBmp = MyPlayerWidgetStyleRenderer.renderCardBackground(
                    source = rawArt,
                    widthPx = 360,
                    heightPx = 108,
                    cornerRadiusPx = 24f,
                    accentColor = accent,
                    blurLevel = 1
                )
                views.setImageViewBitmap(R.id.widget_bg, bgBmp)

                val smallBtnPx = (32f * density).toInt().coerceIn(52, 108)
                val playBtnPx = (42f * density).toInt().coerceIn(68, 136)
                views.setImageViewBitmap(
                    R.id.widget_btn_prev,
                    MyPlayerWidgetStyleRenderer.renderCircleTransportButton(
                        smallBtnPx, accent, MyPlayerWidgetStyleRenderer.TransportIcon.PREV
                    )
                )
                views.setImageViewBitmap(
                    R.id.widget_btn_play_pause,
                    MyPlayerWidgetStyleRenderer.renderCircleTransportButton(playBtnPx, accent, playIcon)
                )
                views.setImageViewBitmap(
                    R.id.widget_btn_next,
                    MyPlayerWidgetStyleRenderer.renderCircleTransportButton(
                        smallBtnPx, accent, MyPlayerWidgetStyleRenderer.TransportIcon.NEXT
                    )
                )

                views.setImageViewBitmap(
                    R.id.widget_progress_bar,
                    MyPlayerWidgetStyleRenderer.renderLinearProgressBar(
                        widthPx = 320,
                        heightPx = 10,
                        progressFraction = progressFraction,
                        accentColor = accent
                    )
                )
            }
        }

        views.setOnClickPendingIntent(
            R.id.widget_root,
            openNowPlayingPendingIntent(context, widgetId)
        )
        views.setOnClickPendingIntent(
            R.id.widget_btn_prev,
            actionPendingIntent(context, widgetId, 1, MyPlayerWidgetActionReceiver.ACTION_PREV)
        )
        views.setOnClickPendingIntent(
            R.id.widget_btn_play_pause,
            actionPendingIntent(context, widgetId, 2, MyPlayerWidgetActionReceiver.ACTION_PLAY_PAUSE)
        )
        views.setOnClickPendingIntent(
            R.id.widget_btn_next,
            actionPendingIntent(context, widgetId, 3, MyPlayerWidgetActionReceiver.ACTION_NEXT)
        )
        return views
    }

    private fun bindRepeatAndShuffle(
        context: Context,
        views: RemoteViews,
        widgetId: Int,
        snapshot: MyPlayerWidgetSnapshotData,
        accent: Int,
        iconSizePx: Int
    ) {
        val mutedAccent = MyPlayerWidgetStyleRenderer.setAlpha(accent, 0x7A)
        val repeatActive = snapshot.repeatMode != Player.REPEAT_MODE_OFF
        val repeatRes = if (snapshot.repeatMode == Player.REPEAT_MODE_ONE) {
            R.drawable.ic_widget_repeat_one
        } else {
            R.drawable.ic_widget_repeat
        }
        views.setImageViewBitmap(
            R.id.widget_btn_repeat,
            MyPlayerWidgetStyleRenderer.renderTintedDrawable(
                context, repeatRes, iconSizePx, if (repeatActive) accent else mutedAccent
            )
        )
        views.setImageViewBitmap(
            R.id.widget_btn_shuffle,
            MyPlayerWidgetStyleRenderer.renderTintedDrawable(
                context, R.drawable.ic_widget_shuffle, iconSizePx,
                if (snapshot.shuffleEnabled) accent else mutedAccent
            )
        )
        views.setOnClickPendingIntent(
            R.id.widget_btn_shuffle,
            actionPendingIntent(context, widgetId, 4, MyPlayerWidgetActionReceiver.ACTION_SHUFFLE)
        )
        views.setOnClickPendingIntent(
            R.id.widget_btn_repeat,
            actionPendingIntent(context, widgetId, 5, MyPlayerWidgetActionReceiver.ACTION_REPEAT)
        )
    }

    private fun openNowPlayingPendingIntent(context: Context, widgetId: Int): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            action = Intent.ACTION_VIEW
            data = Uri.parse("myplayer://nowplaying")
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        return PendingIntent.getActivity(
            context,
            widgetId * 10,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun actionPendingIntent(
        context: Context,
        widgetId: Int,
        slotOffset: Int,
        actionName: String
    ): PendingIntent {
        val intent = Intent(context, MyPlayerWidgetActionReceiver::class.java).apply {
            action = actionName
            data = Uri.parse("myplayer://widget/$widgetId/$actionName")
        }
        return PendingIntent.getBroadcast(
            context,
            widgetId * 10 + slotOffset,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }
}
