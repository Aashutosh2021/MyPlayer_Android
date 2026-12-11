package com.myplayer.app.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Typeface
import android.net.Uri
import android.text.SpannableString
import android.text.Spanned
import android.text.style.ForegroundColorSpan
import android.text.style.StyleSpan
import android.view.View
import android.widget.RemoteViews
import com.myplayer.app.MainActivity
import com.myplayer.app.R
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Shared AppWidgetProvider logic for MyPlayer's 4x1 Pill, 2x2 Square, and 4x2 Wide widgets.
 */
abstract class BaseMyPlayerWidgetProvider : AppWidgetProvider() {

    protected abstract val layoutResId: Int
    protected abstract val artworkSizeDp: Int
    protected open val artworkHeightDp: Int
        get() = artworkSizeDp
    protected abstract val artworkRadiusDp: Float
    protected open val supportsBadge: Boolean = true
    protected open val useMiniPlayerStyle: Boolean = false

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
        val density = app.resources.displayMetrics.density
        val widthPx = (artworkSizeDp * density).toInt().coerceIn(64, 320)
        val heightPx = (artworkHeightDp * density).toInt().coerceIn(64, 320)
        val radiusPx = artworkRadiusDp * density

        val cachedBitmap = MyPlayerWidgetArtworkLoader.getCached(snapshot.artUri, widthPx, radiusPx, heightPx)
        appWidgetIds.forEach { widgetId ->
            val views = buildViews(app, widgetId, snapshot, cachedBitmap)
            appWidgetManager.updateAppWidget(widgetId, views)
        }

        val artUri = snapshot.artUri
        if (cachedBitmap == null && !artUri.isNullOrBlank()) {
            // goAsync() returns null when onUpdate() is invoked directly (e.g. via refreshAllWidgets)
            // outside an active system BroadcastReceiver dispatch.
            val pendingResult: PendingResult? = runCatching { goAsync() }.getOrNull()
            scope.launch {
                try {
                    val fetched = MyPlayerWidgetArtworkLoader.loadRounded(app, artUri, widthPx, radiusPx, heightPx)
                    if (fetched != null) {
                        val latest = MyPlayerWidgetSnapshot.load(app)
                        if (latest.artUri == artUri) {
                            appWidgetIds.forEach { widgetId ->
                                val views = buildViews(app, widgetId, latest, fetched)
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
        artBitmap: Bitmap?
    ): RemoteViews {
        val views = RemoteViews(context.packageName, layoutResId)
        views.setTextViewText(R.id.widget_title, snapshot.title)
        if (useMiniPlayerStyle && snapshot.hasTrack) {
            val prefix = "by  "
            val spannable = SpannableString("$prefix${snapshot.artist}").apply {
                setSpan(ForegroundColorSpan(0xCCFFFFFF.toInt()), 0, prefix.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                setSpan(StyleSpan(Typeface.BOLD), prefix.length, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            }
            views.setTextViewText(R.id.widget_artist, spannable)
        } else {
            views.setTextViewText(R.id.widget_artist, snapshot.artist)
        }

        val playIconRes = when {
            useMiniPlayerStyle && snapshot.isPlaying -> R.drawable.ic_widget_pause_purple
            useMiniPlayerStyle -> R.drawable.ic_widget_play_purple
            snapshot.isPlaying -> R.drawable.ic_widget_pause
            else -> R.drawable.ic_widget_play
        }
        views.setImageViewResource(R.id.widget_btn_play_pause, playIconRes)

        if (useMiniPlayerStyle) {
            views.setProgressBar(
                R.id.widget_progress,
                1000,
                MyPlayerWidgetSnapshot.progressThousandths(snapshot.positionMs, snapshot.durationMs),
                false
            )
            views.setTextViewText(R.id.widget_time_current, MyPlayerWidgetSnapshot.formatTime(snapshot.positionMs))
            views.setTextViewText(R.id.widget_time_total, MyPlayerWidgetSnapshot.formatTime(snapshot.durationMs))
            views.setOnClickPendingIntent(
                R.id.widget_btn_shuffle,
                actionPendingIntent(context, widgetId, 4, MyPlayerWidgetActionReceiver.ACTION_SHUFFLE)
            )
            views.setOnClickPendingIntent(
                R.id.widget_btn_repeat,
                actionPendingIntent(context, widgetId, 5, MyPlayerWidgetActionReceiver.ACTION_REPEAT)
            )
        }

        if (artBitmap != null) {
            views.setImageViewBitmap(R.id.widget_art, artBitmap)
        } else {
            views.setImageViewResource(R.id.widget_art, R.drawable.ic_widget_note)
        }

        if (supportsBadge) {
            val badgeText = if (snapshot.hasTrack) "NOW PLAYING" else ""
            if (badgeText.isNotEmpty()) {
                views.setViewVisibility(R.id.widget_badge, View.VISIBLE)
                views.setTextViewText(R.id.widget_badge, badgeText)
            } else {
                views.setViewVisibility(R.id.widget_badge, View.GONE)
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
