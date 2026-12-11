package com.myplayer.app.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.view.View
import android.widget.RemoteViews
import com.myplayer.app.MainActivity
import com.myplayer.app.R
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
    protected abstract val artworkRadiusDp: Float
    protected open val supportsBadge: Boolean = true

    companion object {
        private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    }

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        val app = context.applicationContext
        val snapshot = MyPlayerWidgetSnapshot.load(app)
        val density = app.resources.displayMetrics.density
        val sizePx = (artworkSizeDp * density).toInt().coerceIn(64, 320)
        val radiusPx = artworkRadiusDp * density

        val cachedBitmap = MyPlayerWidgetArtworkLoader.getCached(snapshot.artUri, sizePx, radiusPx)
        appWidgetIds.forEach { widgetId ->
            val views = buildViews(app, widgetId, snapshot, cachedBitmap)
            appWidgetManager.updateAppWidget(widgetId, views)
        }

        val artUri = snapshot.artUri
        if (cachedBitmap == null && !artUri.isNullOrBlank()) {
            val pendingResult = goAsync()
            scope.launch {
                try {
                    val fetched = MyPlayerWidgetArtworkLoader.loadRounded(app, artUri, sizePx, radiusPx)
                    if (fetched != null) {
                        val latest = MyPlayerWidgetSnapshot.load(app)
                        if (latest.artUri == artUri) {
                            appWidgetIds.forEach { widgetId ->
                                val views = buildViews(app, widgetId, latest, fetched)
                                appWidgetManager.updateAppWidget(widgetId, views)
                            }
                        }
                    }
                } finally {
                    pendingResult.finish()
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
        views.setTextViewText(R.id.widget_artist, snapshot.artist)
        views.setImageViewResource(
            R.id.widget_btn_play_pause,
            if (snapshot.isPlaying) R.drawable.ic_widget_pause else R.drawable.ic_widget_play
        )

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
