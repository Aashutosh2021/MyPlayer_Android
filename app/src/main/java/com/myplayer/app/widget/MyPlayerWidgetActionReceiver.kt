package com.myplayer.app.widget

import android.appwidget.AppWidgetManager
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.myplayer.app.playback.MusicService
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Background-safe widget action dispatcher.
 * Uses MediaController + SessionToken (never startForegroundService from a BroadcastReceiver)
 * to survive Android 12+ background launch restrictions.
 */
class MyPlayerWidgetActionReceiver : BroadcastReceiver() {

    companion object {
        const val ACTION_PLAY_PAUSE = "com.myplayer.app.widget.ACTION_PLAY_PAUSE"
        const val ACTION_NEXT = "com.myplayer.app.widget.ACTION_NEXT"
        const val ACTION_PREV = "com.myplayer.app.widget.ACTION_PREV"
        const val ACTION_SHUFFLE = "com.myplayer.app.widget.ACTION_SHUFFLE"
        const val ACTION_REPEAT = "com.myplayer.app.widget.ACTION_REPEAT"

        private const val CONTROLLER_TIMEOUT_MS = 2_400L
        private const val COMMAND_SETTLE_MS = 220L
        private val actionErrorHandler = CoroutineExceptionHandler { _, _ -> }
        private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate + actionErrorHandler)

        fun refreshAllWidgets(context: Context) {
            val app = context.applicationContext
            val manager = AppWidgetManager.getInstance(app)
            val providers: List<Pair<Class<out BaseMyPlayerWidgetProvider>, () -> BaseMyPlayerWidgetProvider>> = listOf(
                MyPlayerPillWidgetProvider::class.java to { MyPlayerPillWidgetProvider() },
                MyPlayerSquareWidgetProvider::class.java to { MyPlayerSquareWidgetProvider() },
                MyPlayerWideWidgetProvider::class.java to { MyPlayerWideWidgetProvider() }
            )
            providers.forEach { (clazz, factory) ->
                runCatching {
                    val ids = manager.getAppWidgetIds(ComponentName(app, clazz))
                    if (ids.isNotEmpty()) {
                        factory().onUpdate(app, manager, ids)
                    }
                }
            }
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        val app = context.applicationContext

        if (action == MyPlayerWidgetSnapshot.ACTION_REFRESH_WIDGETS) {
            refreshAllWidgets(app)
            return
        }

        if (action != ACTION_PLAY_PAUSE &&
            action != ACTION_NEXT &&
            action != ACTION_PREV &&
            action != ACTION_SHUFFLE &&
            action != ACTION_REPEAT
        ) {
            return
        }

        val pendingResult: PendingResult? = runCatching { goAsync() }.getOrNull()
        scope.launch {
            try {
                withTimeoutOrNull(CONTROLLER_TIMEOUT_MS) {
                    val token = SessionToken(app, ComponentName(app, MusicService::class.java))
                    val future = MediaController.Builder(app, token).buildAsync()
                    val controller = kotlin.coroutines.suspendCoroutine<MediaController?> { cont ->
                        future.addListener(
                            {
                                val ctrl = runCatching { future.get() }.getOrNull()
                                cont.resumeWith(Result.success(ctrl))
                            },
                            ContextCompat.getMainExecutor(app)
                        )
                    }
                    try {
                        if (controller != null) {
                            when (action) {
                                ACTION_PLAY_PAUSE -> {
                                    if (controller.isPlaying) {
                                        controller.pause()
                                    } else {
                                        controller.play()
                                    }
                                }
                                ACTION_NEXT -> controller.seekToNextMediaItem()
                                ACTION_PREV -> controller.seekToPreviousMediaItem()
                                ACTION_SHUFFLE -> controller.shuffleModeEnabled = !controller.shuffleModeEnabled
                                ACTION_REPEAT -> {
                                    controller.repeatMode = when (controller.repeatMode) {
                                        androidx.media3.common.Player.REPEAT_MODE_OFF -> androidx.media3.common.Player.REPEAT_MODE_ALL
                                        androidx.media3.common.Player.REPEAT_MODE_ALL -> androidx.media3.common.Player.REPEAT_MODE_ONE
                                        else -> androidx.media3.common.Player.REPEAT_MODE_OFF
                                    }
                                }
                            }
                            delay(COMMAND_SETTLE_MS)
                            val snap = MyPlayerWidgetSnapshot.load(app)
                            MyPlayerWidgetSnapshot.update(
                                context = app,
                                title = controller.mediaMetadata.title?.toString() ?: snap.title,
                                artist = controller.mediaMetadata.artist?.toString() ?: snap.artist,
                                artUri = snap.artUri,
                                isPlaying = controller.isPlaying,
                                positionMs = controller.currentPosition.coerceAtLeast(0L),
                                durationMs = controller.duration.takeIf { it > 0L } ?: snap.durationMs,
                                shuffleEnabled = controller.shuffleModeEnabled,
                                repeatMode = controller.repeatMode
                            )
                            refreshAllWidgets(app)
                        }
                    } finally {
                        MediaController.releaseFuture(future)
                    }
                }
            } catch (_: Throwable) {
                // Never let widget action failures crash the app process.
            } finally {
                runCatching { pendingResult?.finish() }
            }
        }
    }
}
