package com.myplayer.app.data.alarm

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log
import java.util.Calendar

/**
 * Exact-alarm scheduler for [MusicAlarmStore] entries.
 *
 * Uses [AlarmManager.setExactAndAllowWhileIdle] when permitted and falls back safely
 * to [AlarmManager.setAndAllowWhileIdle] on Android 12+ when exact alarm access is unavailable.
 */
object MusicAlarmScheduler {
    private const val TAG = "MusicAlarmScheduler"

    const val ACTION_MUSIC_ALARM = "com.myplayer.app.ACTION_MUSIC_ALARM"
    const val EXTRA_ALARM_ID = "alarm_id"
    const val EXTRA_PLAYLIST_ID = "playlist_id"
    const val EXTRA_ALARM_LABEL = "alarm_label"
    const val EXTRA_RANDOM_SONG = "random_song"

    private const val KEY_SCHEDULED_IDS = "scheduled_alarm_ids"

    /**
     * Computes the next trigger timestamp (epoch ms) strictly after [nowMs] using
     * [MusicAlarmEntry.daysMask] (bit 0 = Sunday .. bit 6 = Saturday; `0` = one-time alarm).
     */
    fun computeNextTriggerTimeMs(
        hour: Int,
        minute: Int,
        daysMask: Int,
        nowMs: Long = System.currentTimeMillis(),
    ): Long {
        val safeHour = hour.coerceIn(0, 23)
        val safeMinute = minute.coerceIn(0, 59)
        val masked = daysMask and MusicAlarmEntry.ALL_DAYS_MASK

        val candidate = Calendar.getInstance().apply {
            timeInMillis = nowMs
            set(Calendar.HOUR_OF_DAY, safeHour)
            set(Calendar.MINUTE, safeMinute)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }

        if (masked == 0) {
            if (candidate.timeInMillis <= nowMs) {
                candidate.add(Calendar.DAY_OF_YEAR, 1)
            }
            return candidate.timeInMillis
        }

        for (dayOffset in 0..7) {
            val check = (candidate.clone() as Calendar).apply {
                add(Calendar.DAY_OF_YEAR, dayOffset)
            }
            val bitIndex = check.get(Calendar.DAY_OF_WEEK) - 1
            if (bitIndex in 0..6 && (masked and (1 shl bitIndex)) != 0 && check.timeInMillis > nowMs) {
                return check.timeInMillis
            }
        }

        // Unreachable for any non-zero 7-bit mask, kept as a safe 24h fallback.
        return nowMs + 24L * 60L * 60L * 1000L
    }

    /**
     * Overload accepting `Set<Int>` values from `Calendar.SUNDAY` (1) .. `Calendar.SATURDAY` (7).
     * An empty set represents a one-time alarm.
     */
    fun computeNextTriggerTimeMs(
        hour: Int,
        minute: Int,
        daysOfWeek: Set<Int>,
        nowMs: Long = System.currentTimeMillis(),
    ): Long {
        var mask = 0
        for (day in daysOfWeek) {
            val bitIndex = day - 1
            if (bitIndex in 0..6) {
                mask = mask or (1 shl bitIndex)
            }
        }
        return computeNextTriggerTimeMs(hour, minute, mask, nowMs)
    }

    /**
     * Reconciles [AlarmManager] with all persisted alarms in [MusicAlarmStore].
     * Cancels stale/disabled PendingIntents and schedules every enabled alarm.
     */
    fun syncAll(context: Context) {
        val appContext = context.applicationContext
        val alarmManager = appContext.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val prefs = appContext.getSharedPreferences(MusicAlarmStore.PREFS_NAME, Context.MODE_PRIVATE)

        val previousIds = prefs.getStringSet(KEY_SCHEDULED_IDS, emptySet()).orEmpty().toSet()
        val allAlarms = MusicAlarmStore.loadAll(appContext)
        val activeIds = mutableSetOf<String>()

        // Cancel previously tracked alarms cleanly first so removed/edited entries never linger.
        for (oldId in previousIds) {
            cancelPendingIntent(appContext, alarmManager, oldId)
        }
        for (alarm in allAlarms) {
            if (!alarm.enabled) {
                cancelPendingIntent(appContext, alarmManager, alarm.id)
                continue
            }
            scheduleAlarm(appContext, alarmManager, alarm)
            activeIds.add(alarm.id)
        }

        prefs.edit().putStringSet(KEY_SCHEDULED_IDS, activeIds).apply()
    }

    /** Cancels any scheduled alarm matching [alarmId]. */
    fun cancelAlarm(context: Context, alarmId: String) {
        if (alarmId.isBlank()) return
        val appContext = context.applicationContext
        val alarmManager = appContext.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        cancelPendingIntent(appContext, alarmManager, alarmId)

        val prefs = appContext.getSharedPreferences(MusicAlarmStore.PREFS_NAME, Context.MODE_PRIVATE)
        val remaining = prefs.getStringSet(KEY_SCHEDULED_IDS, emptySet()).orEmpty().toMutableSet()
        if (remaining.remove(alarmId)) {
            prefs.edit().putStringSet(KEY_SCHEDULED_IDS, remaining).apply()
        }
    }

    private fun scheduleAlarm(
        context: Context,
        alarmManager: AlarmManager,
        entry: MusicAlarmEntry,
    ) {
        val triggerAtMs = computeNextTriggerTimeMs(entry.hour, entry.minute, entry.daysMask)
        val label = entry.playlistName.ifBlank { "MyPlayer Music Alarm" }
        val pendingIntent = buildPendingIntent(
            context = context,
            alarmId = entry.id,
            playlistId = entry.playlistId,
            label = label,
            randomSong = entry.randomSong,
            flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        ) ?: return

        val canUseExact = Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
            runCatching { alarmManager.canScheduleExactAlarms() }.getOrDefault(false)

        try {
            if (canUseExact) {
                alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMs, pendingIntent)
            } else {
                alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMs, pendingIntent)
            }
        } catch (e: SecurityException) {
            Log.w(TAG, "Exact alarm denied for ${entry.id}; falling back to inexact allowWhileIdle", e)
            runCatching {
                alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMs, pendingIntent)
            }
        }
    }

    private fun cancelPendingIntent(
        context: Context,
        alarmManager: AlarmManager,
        alarmId: String,
    ) {
        val existing = buildPendingIntent(
            context = context,
            alarmId = alarmId,
            playlistId = "",
            label = "",
            randomSong = false,
            flags = PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE,
        ) ?: return
        runCatching {
            alarmManager.cancel(existing)
            existing.cancel()
        }
    }

    private fun buildPendingIntent(
        context: Context,
        alarmId: String,
        playlistId: String,
        label: String,
        randomSong: Boolean,
        flags: Int,
    ): PendingIntent? {
        val intent = Intent(context, MusicAlarmReceiver::class.java).apply {
            action = ACTION_MUSIC_ALARM
            putExtra(EXTRA_ALARM_ID, alarmId)
            putExtra(EXTRA_PLAYLIST_ID, playlistId)
            putExtra(EXTRA_ALARM_LABEL, label)
            putExtra(EXTRA_RANDOM_SONG, randomSong)
        }
        return PendingIntent.getBroadcast(context, requestCodeFor(alarmId), intent, flags)
    }

    private fun requestCodeFor(alarmId: String): Int = alarmId.hashCode() and 0x7FFFFFFF
}
