package com.myplayer.app.playback

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.database.ContentObserver
import android.media.AudioManager
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.core.content.ContextCompat
import kotlin.math.ceil

/**
 * Pure unit-testable state machine preventing spurious auto-pause/auto-resume loops.
 */
class ZeroVolumeGate {
    enum class Action { NONE, PAUSE, RESUME }

    private var lastIsZero: Boolean? = null
    var pausedByZeroVolume: Boolean = false
        private set

    fun onVolumeSample(
        volume: Int,
        isMuted: Boolean,
        isPlaying: Boolean,
        isCasting: Boolean
    ): Action {
        val nowZero = volume <= 0 || isMuted
        val prevZero = lastIsZero
        lastIsZero = nowZero

        if (prevZero == null) return Action.NONE
        if (isCasting) {
            if (!nowZero) pausedByZeroVolume = false
            return Action.NONE
        }
        if (!prevZero && nowZero) {
            return if (isPlaying) {
                pausedByZeroVolume = true
                Action.PAUSE
            } else {
                Action.NONE
            }
        }
        if (prevZero && !nowZero && pausedByZeroVolume) {
            pausedByZeroVolume = false
            return if (!isPlaying) Action.RESUME else Action.NONE
        }
        return Action.NONE
    }

    /** Clears pending auto-resume whenever the user manually plays, pauses, skips, or changes route. */
    fun onManualAction() {
        pausedByZeroVolume = false
    }

    fun reset() {
        lastIsZero = null
        pausedByZeroVolume = false
    }
}

/**
 * Dual-signal (ContentObserver + VOLUME_CHANGED_ACTION) observer that auto-pauses playback when
 * media volume hits 0 and cleanly auto-resumes when volume is turned back up.
 */
class ZeroVolumePlaybackObserver(
    private val context: Context,
    private val isEnabled: () -> Boolean,
    private val isPlaying: () -> Boolean,
    private val isCasting: () -> Boolean,
    private val onAutoPause: () -> Unit,
    private val onAutoResume: () -> Unit
) {
    companion object {
        private const val ACTION_VOLUME_CHANGED = "android.media.VOLUME_CHANGED_ACTION"
        private const val EXTRA_STREAM_TYPE = "android.media.EXTRA_VOLUME_STREAM_TYPE"
    }

    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    private val mainHandler = Handler(Looper.getMainLooper())
    private val gate = ZeroVolumeGate()
    private var registered = false
    private var consecutiveZeroCount = 0
    private val evaluateRunnable = Runnable { evaluateCurrentVolume(isBaseline = false) }
    private val confirmZeroRunnable = Runnable { evaluateCurrentVolume(isBaseline = false) }

    private val settingsObserver = object : ContentObserver(mainHandler) {
        override fun onChange(selfChange: Boolean) {
            onChange(selfChange, null)
        }

        override fun onChange(selfChange: Boolean, uri: Uri?) {
            val uriStr = uri?.toString().orEmpty()
            if (uriStr.isNotEmpty() &&
                !uriStr.contains("volume", ignoreCase = true) &&
                !uriStr.contains("mute", ignoreCase = true)
            ) {
                return
            }
            mainHandler.removeCallbacks(evaluateRunnable)
            mainHandler.removeCallbacks(confirmZeroRunnable)
            mainHandler.postDelayed(evaluateRunnable, 350L)
        }
    }

    private val volumeReceiver = object : BroadcastReceiver() {
        override fun onReceive(ctx: Context?, intent: Intent?) {
            if (intent?.action != ACTION_VOLUME_CHANGED) return
            val stream = intent.getIntExtra(EXTRA_STREAM_TYPE, AudioManager.STREAM_MUSIC)
            if (stream != AudioManager.STREAM_MUSIC) return
            mainHandler.removeCallbacks(evaluateRunnable)
            mainHandler.removeCallbacks(confirmZeroRunnable)
            mainHandler.postDelayed(evaluateRunnable, 350L)
        }
    }

    fun start() {
        if (registered) return
        registered = true
        consecutiveZeroCount = 0
        gate.reset()
        runCatching {
            context.contentResolver.registerContentObserver(
                Settings.System.CONTENT_URI,
                true,
                settingsObserver
            )
            val filter = IntentFilter(ACTION_VOLUME_CHANGED)
            ContextCompat.registerReceiver(
                context,
                volumeReceiver,
                filter,
                ContextCompat.RECEIVER_EXPORTED
            )
        }
        // Establish initial baseline without triggering pause/resume on startup
        evaluateCurrentVolume(isBaseline = true)
    }

    fun stop() {
        if (!registered) return
        registered = false
        consecutiveZeroCount = 0
        mainHandler.removeCallbacks(evaluateRunnable)
        mainHandler.removeCallbacks(confirmZeroRunnable)
        gate.reset()
        runCatching { context.contentResolver.unregisterContentObserver(settingsObserver) }
        runCatching { context.unregisterReceiver(volumeReceiver) }
    }

    fun onManualPlaybackAction() {
        consecutiveZeroCount = 0
        mainHandler.removeCallbacks(confirmZeroRunnable)
        gate.onManualAction()
    }

    private fun evaluateCurrentVolume(isBaseline: Boolean) {
        val am = audioManager ?: return
        if (!isEnabled()) {
            consecutiveZeroCount = 0
            mainHandler.removeCallbacks(confirmZeroRunnable)
            gate.onManualAction()
            return
        }
        val currentVol = am.getStreamVolume(AudioManager.STREAM_MUSIC)
        val isMuted = runCatching { am.isStreamMute(AudioManager.STREAM_MUSIC) }.getOrDefault(false)
        val isZeroOrMuted = currentVol <= 0 || isMuted
        if (!isBaseline && isZeroOrMuted) {
            consecutiveZeroCount++
            if (consecutiveZeroCount < 2) {
                // Require 2 consecutive zero/muted readings ~700ms apart to avoid BT A2DP Absolute Volume sync glitches
                mainHandler.removeCallbacks(confirmZeroRunnable)
                mainHandler.postDelayed(confirmZeroRunnable, 700L)
                return
            }
        } else {
            consecutiveZeroCount = 0
            mainHandler.removeCallbacks(confirmZeroRunnable)
        }
        when (gate.onVolumeSample(currentVol, isMuted, isPlaying(), isCasting())) {
            ZeroVolumeGate.Action.PAUSE -> onAutoPause()
            ZeroVolumeGate.Action.RESUME -> {
                // Ensure resumed playback lands at least at a 10% audible floor
                val maxVol = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
                val minAudible = ceil(maxVol * 0.10).toInt().coerceIn(1, maxVol)
                if (currentVol < minAudible && !isMuted) {
                    runCatching { am.setStreamVolume(AudioManager.STREAM_MUSIC, minAudible, 0) }
                }
                onAutoResume()
            }
            ZeroVolumeGate.Action.NONE -> Unit
        }
    }
}
