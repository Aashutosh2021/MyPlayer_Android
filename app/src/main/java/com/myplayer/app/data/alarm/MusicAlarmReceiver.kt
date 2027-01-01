package com.myplayer.app.data.alarm

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.myplayer.app.MainActivity
import com.myplayer.app.R

/**
 * Handles alarm triggers and boot/time-change reschedules for [MusicAlarmScheduler].
 */
class MusicAlarmReceiver : BroadcastReceiver() {

    companion object {
        private const val TAG = "MusicAlarmReceiver"
        private const val CHANNEL_ID = "music_alarm_channel"
        private const val BASE_NOTIFICATION_ID = 9400
    }

    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        val appContext = context.applicationContext

        when (action) {
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED,
            -> {
                runCatching { MusicAlarmScheduler.syncAll(appContext) }
                    .onFailure { Log.w(TAG, "Failed to reschedule alarms on $action", it) }
            }

            MusicAlarmScheduler.ACTION_MUSIC_ALARM -> {
                handleAlarmFired(appContext, intent)
            }
        }
    }

    private fun handleAlarmFired(context: Context, intent: Intent) {
        val alarmId = intent.getStringExtra(MusicAlarmScheduler.EXTRA_ALARM_ID).orEmpty()
        val stored = if (alarmId.isNotBlank()) MusicAlarmStore.getById(context, alarmId) else null
        val playlistId = intent.getStringExtra(MusicAlarmScheduler.EXTRA_PLAYLIST_ID)
            ?.takeIf { it.isNotBlank() }
            ?: stored?.playlistId.orEmpty()
        val label = intent.getStringExtra(MusicAlarmScheduler.EXTRA_ALARM_LABEL)
            ?.takeIf { it.isNotBlank() }
            ?: stored?.playlistName?.takeIf { it.isNotBlank() }
            ?: "MyPlayer Music Alarm"
        val randomSong = if (intent.hasExtra(MusicAlarmScheduler.EXTRA_RANDOM_SONG)) {
            intent.getBooleanExtra(MusicAlarmScheduler.EXTRA_RANDOM_SONG, false)
        } else {
            stored?.randomSong ?: false
        }

        val deepLinkUri = Uri.Builder()
            .scheme("myplayer")
            .authority("alarm_play")
            .appendQueryParameter("playlistId", playlistId)
            .appendQueryParameter("alarmId", alarmId)
            .build()

        val launchIntent = Intent(context, MainActivity::class.java).apply {
            action = Intent.ACTION_VIEW
            data = deepLinkUri
            putExtra(MusicAlarmScheduler.EXTRA_ALARM_ID, alarmId)
            putExtra(MusicAlarmScheduler.EXTRA_PLAYLIST_ID, playlistId)
            putExtra(MusicAlarmScheduler.EXTRA_ALARM_LABEL, label)
            putExtra(MusicAlarmScheduler.EXTRA_RANDOM_SONG, randomSong)
            addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP
            )
        }

        postWakeNotification(context, alarmId, label, launchIntent)

        // Best-effort foreground launch; full-screen notification covers restricted background starts.
        runCatching { context.startActivity(launchIntent) }
            .onFailure { Log.d(TAG, "Direct activity launch deferred to notification: ${it.message}") }

        // Disable one-shot alarms, reschedule repeating ones, and reconcile AlarmManager.
        if (stored != null && stored.daysMask == 0) {
            MusicAlarmStore.setEnabled(context, stored.id, false)
        }
        runCatching { MusicAlarmScheduler.syncAll(context) }
            .onFailure { Log.w(TAG, "Failed to sync alarms after trigger", it) }
    }

    private fun postWakeNotification(
        context: Context,
        alarmId: String,
        label: String,
        launchIntent: Intent,
    ) {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        if (nm.getNotificationChannel(CHANNEL_ID) == null) {
            nm.createNotificationChannel(
                NotificationChannel(
                    CHANNEL_ID,
                    "Music Alarms",
                    NotificationManager.IMPORTANCE_HIGH,
                ).apply {
                    description = "Wakes you up with your scheduled music alarm"
                    enableVibration(true)
                }
            )
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS)
            != PackageManager.PERMISSION_GRANTED
        ) {
            return
        }

        val requestCode = (alarmId.ifBlank { "default" }.hashCode() and 0x7FFFFFFF)
        val pendingIntent = PendingIntent.getActivity(
            context,
            requestCode,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(label)
            .setContentText("Tap to start your scheduled alarm playback")
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setContentIntent(pendingIntent)
            .setFullScreenIntent(pendingIntent, true)
            .setAutoCancel(true)
            .build()

        val notificationId = BASE_NOTIFICATION_ID + (requestCode % 500)
        runCatching { nm.notify(notificationId, notification) }
            .onFailure { Log.w(TAG, "Failed to post alarm notification", it) }
    }
}
