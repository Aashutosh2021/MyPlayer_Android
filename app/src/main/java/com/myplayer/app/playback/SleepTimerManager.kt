package com.myplayer.app.playback

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.PI
import kotlin.math.cos

/**
 * Pure schedule-window evaluator for Daily / Weekdays / Weekends sleep timers.
 */
object SleepTimerScheduleEvaluator {
    fun isDayMatching(dayOfWeek: DayOfWeek, mode: String): Boolean = when (mode.lowercase()) {
        "weekdays" -> dayOfWeek in DayOfWeek.MONDAY..DayOfWeek.FRIDAY
        "weekends" -> dayOfWeek == DayOfWeek.SATURDAY || dayOfWeek == DayOfWeek.SUNDAY
        else -> true
    }

    /**
     * Returns true when [nowTime] sits inside a 6-hour active sleep-bedtime window starting at [startHHmm]
     * (handling overnight midnight rollovers such as 22:30 -> 04:30 cleanly).
     */
    fun isWithinScheduleWindow(
        nowTime: LocalTime,
        dayOfWeek: DayOfWeek,
        mode: String,
        startHHmm: String
    ): Boolean {
        val parts = startHHmm.trim().split(":")
        val startHour = parts.getOrNull(0)?.toIntOrNull()?.coerceIn(0, 23) ?: return false
        val startMinute = parts.getOrNull(1)?.toIntOrNull()?.coerceIn(0, 59) ?: 0
        val startMinOfDay = startHour * 60 + startMinute
        val nowMinOfDay = nowTime.hour * 60 + nowTime.minute
        val windowMin = 360 // 6-hour overnight bedtime window

        val elapsed = (nowMinOfDay - startMinOfDay + 1440) % 1440
        if (elapsed >= windowMin) return false

        // If the window crossed midnight into early morning, match the day the bedtime started.
        val effectiveDay = if (nowMinOfDay < startMinOfDay) dayOfWeek.minus(1) else dayOfWeek
        return isDayMatching(effectiveDay, mode)
    }

    /**
     * Computes equal-power-like cosine-squared fade gain from 1.0f down to 0.0f
     * over the final [fadeWindowMs] milliseconds.
     */
    fun computeFadeGain(remainingMs: Long, fadeWindowMs: Long): Float {
        if (fadeWindowMs <= 0L || remainingMs >= fadeWindowMs) return 1f
        if (remainingMs <= 0L) return 0f
        val elapsedFraction = 1f - (remainingMs.toFloat() / fadeWindowMs.toFloat()).coerceIn(0f, 1f)
        val c = cos(elapsedFraction * (PI / 2.0)).toFloat()
        return (c * c).coerceIn(0f, 1f)
    }
}

@Singleton
class SleepTimerManager @Inject constructor() {
    companion object {
        private const val FADE_TICK_MS = 200L
    }

    private val _sleepTimerRemainingSeconds = MutableStateFlow(-1L)
    val sleepTimerRemainingSeconds: StateFlow<Long> = _sleepTimerRemainingSeconds.asStateFlow()

    private val _pauseWhenSongEnd = MutableStateFlow(false)
    val pauseWhenSongEnd: StateFlow<Boolean> = _pauseWhenSongEnd.asStateFlow()

    private var sleepTimerJob: Job? = null
    private var endOfTrackCallback: (() -> Unit)? = null
    private var fadeGainCallback: ((Float) -> Unit)? = null
    private var lastScheduledTriggerDate: String? = null

    @Volatile
    var isFading: Boolean = false
        private set

    val isTimerActive: Boolean
        get() = _sleepTimerRemainingSeconds.value > 0L || _pauseWhenSongEnd.value

    fun startSleepTimer(
        scope: CoroutineScope,
        minutes: Int,
        fadeOutSeconds: Int = 45,
        stopAfterCurrentSongOnTimeout: Boolean = false,
        remainingSongMsProvider: () -> Long = { -1L },
        onFadeGainChanged: (Float) -> Unit = {},
        onTimerEnd: () -> Unit
    ) {
        if (minutes <= 0) {
            cancelSleepTimer()
            return
        }
        sleepTimerJob?.cancel()
        _pauseWhenSongEnd.value = false
        endOfTrackCallback = onTimerEnd
        fadeGainCallback = onFadeGainChanged
        isFading = false
        onFadeGainChanged(1f)

        val totalMs = minutes * 60_000L
        val fadeMs = (fadeOutSeconds.coerceIn(0, 60) * 1000L).coerceAtMost(totalMs)
        _sleepTimerRemainingSeconds.value = totalMs / 1000L

        sleepTimerJob = scope.launch {
            try {
                var remainingMs = totalMs
                while (remainingMs > 0L && isActive) {
                    val step = minOf(FADE_TICK_MS, remainingMs)
                    delay(step)
                    remainingMs -= step
                    val sec = ((remainingMs + 999L) / 1000L).coerceAtLeast(0L)
                    if (_sleepTimerRemainingSeconds.value != sec) {
                        _sleepTimerRemainingSeconds.value = sec
                    }
                    if (!stopAfterCurrentSongOnTimeout && fadeMs > 0L && remainingMs <= fadeMs) {
                        isFading = true
                        onFadeGainChanged(SleepTimerScheduleEvaluator.computeFadeGain(remainingMs, fadeMs))
                    }
                }
                if (isActive) {
                    if (stopAfterCurrentSongOnTimeout) {
                        _sleepTimerRemainingSeconds.value = -1L
                        beginEndOfTrackLoop(fadeOutSeconds, remainingSongMsProvider, onFadeGainChanged, onTimerEnd)
                    } else {
                        onTimerEnd()
                        resetInternal(onFadeGainChanged)
                    }
                }
            } finally {
                if (!isActive) {
                    isFading = false
                    onFadeGainChanged(1f)
                }
            }
        }
    }

    fun startEndOfTrackTimer(
        scope: CoroutineScope,
        fadeOutSeconds: Int = 45,
        remainingSongMsProvider: () -> Long,
        onFadeGainChanged: (Float) -> Unit = {},
        onTimerEnd: () -> Unit
    ) {
        sleepTimerJob?.cancel()
        _sleepTimerRemainingSeconds.value = -1L
        endOfTrackCallback = onTimerEnd
        fadeGainCallback = onFadeGainChanged
        isFading = false
        onFadeGainChanged(1f)

        sleepTimerJob = scope.launch {
            try {
                beginEndOfTrackLoop(fadeOutSeconds, remainingSongMsProvider, onFadeGainChanged, onTimerEnd)
            } finally {
                isFading = false
                onFadeGainChanged(1f)
            }
        }
    }

    private suspend fun beginEndOfTrackLoop(
        fadeOutSeconds: Int,
        remainingSongMsProvider: () -> Long,
        onFadeGainChanged: (Float) -> Unit,
        onTimerEnd: () -> Unit
    ) {
        _pauseWhenSongEnd.value = true
        val maxFadeMs = fadeOutSeconds.coerceIn(0, 60) * 1000L
        while (kotlinx.coroutines.currentCoroutineContext().isActive && _pauseWhenSongEnd.value) {
            val remMs = remainingSongMsProvider()
            if (maxFadeMs > 0L && remMs in 1L..maxFadeMs) {
                isFading = true
                onFadeGainChanged(SleepTimerScheduleEvaluator.computeFadeGain(remMs, maxFadeMs))
            }
            if (remMs in 0L..120L) {
                onTimerEnd()
                resetInternal(onFadeGainChanged)
                return
            }
            delay(FADE_TICK_MS)
        }
    }

    /**
     * Called by [MusicService] on track transition or STATE_ENDED before repeat/autoplay triggers.
     * Returns true if the timer consumed the event and paused playback.
     */
    fun notifySongTransitionOrEnded(): Boolean {
        if (!_pauseWhenSongEnd.value) return false
        val cb = endOfTrackCallback
        val fadeCb = fadeGainCallback ?: {}
        resetInternal(fadeCb)
        cb?.invoke()
        return true
    }

    fun tryArmScheduledTimer(
        enabled: Boolean,
        mode: String,
        startHHmm: String,
        durationMinutes: Int,
        fadeOutSeconds: Int,
        stopAfterCurrentSong: Boolean,
        scope: CoroutineScope,
        remainingSongMsProvider: () -> Long,
        onFadeGainChanged: (Float) -> Unit,
        onTimerEnd: () -> Unit
    ): Boolean {
        if (!enabled || isTimerActive) return false
        val now = LocalTime.now()
        val today = LocalDate.now()
        val ok = SleepTimerScheduleEvaluator.isWithinScheduleWindow(now, today.dayOfWeek, mode, startHHmm)
        if (!ok) return false

        val windowKey = "${today}_$startHHmm"
        if (lastScheduledTriggerDate == windowKey) return false
        lastScheduledTriggerDate = windowKey

        startSleepTimer(
            scope = scope,
            minutes = durationMinutes.coerceIn(5, 180),
            fadeOutSeconds = fadeOutSeconds,
            stopAfterCurrentSongOnTimeout = stopAfterCurrentSong,
            remainingSongMsProvider = remainingSongMsProvider,
            onFadeGainChanged = onFadeGainChanged,
            onTimerEnd = onTimerEnd
        )
        return true
    }

    fun cancelSleepTimer() {
        sleepTimerJob?.cancel()
        sleepTimerJob = null
        resetInternal(fadeGainCallback ?: {})
    }

    private fun resetInternal(onFadeGainChanged: (Float) -> Unit) {
        isFading = false
        _pauseWhenSongEnd.value = false
        _sleepTimerRemainingSeconds.value = -1L
        endOfTrackCallback = null
        onFadeGainChanged(1f)
    }
}
