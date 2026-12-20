package com.myplayer.app.data.download

import android.content.Context
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Manages Offline Mode ("Downloaded Only"), Smart Downloads (auto-downloading
 * top-played tracks on Wi-Fi), and Auto-Sync Downloaded Playlists preferences.
 */
@Singleton
class SmartDownloadManager @Inject constructor(
    @param:ApplicationContext private val context: Context
) {
    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _offlineModeEnabled = MutableStateFlow(prefs.getBoolean(KEY_OFFLINE_MODE, false))
    val offlineModeEnabled: StateFlow<Boolean> = _offlineModeEnabled.asStateFlow()

    private val _smartDownloadsEnabled = MutableStateFlow(prefs.getBoolean(KEY_SMART_DOWNLOADS, false))
    val smartDownloadsEnabled: StateFlow<Boolean> = _smartDownloadsEnabled.asStateFlow()

    private val _smartDownloadLimit = MutableStateFlow(prefs.getInt(KEY_SMART_LIMIT, 20).coerceIn(5, 100))
    val smartDownloadLimit: StateFlow<Int> = _smartDownloadLimit.asStateFlow()

    private val _autoSyncPlaylistsEnabled = MutableStateFlow(prefs.getBoolean(KEY_AUTO_SYNC_PLAYLISTS, true))
    val autoSyncPlaylistsEnabled: StateFlow<Boolean> = _autoSyncPlaylistsEnabled.asStateFlow()

    fun setOfflineMode(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_OFFLINE_MODE, enabled).apply()
        _offlineModeEnabled.value = enabled
    }

    fun setSmartDownloadsEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_SMART_DOWNLOADS, enabled).apply()
        _smartDownloadsEnabled.value = enabled
        if (enabled) {
            schedulePeriodicSmartDownloads()
        } else {
            cancelPeriodicSmartDownloads()
        }
    }

    fun setSmartDownloadLimit(limit: Int) {
        val clamped = limit.coerceIn(5, 100)
        prefs.edit().putInt(KEY_SMART_LIMIT, clamped).apply()
        _smartDownloadLimit.value = clamped
    }

    fun setAutoSyncPlaylists(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_AUTO_SYNC_PLAYLISTS, enabled).apply()
        _autoSyncPlaylistsEnabled.value = enabled
    }

    fun schedulePeriodicSmartDownloads() {
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.UNMETERED)
            .setRequiresBatteryNotLow(true)
            .build()
        val request = PeriodicWorkRequestBuilder<SmartDownloadWorker>(24, TimeUnit.HOURS)
            .setConstraints(constraints)
            .addTag(WORK_TAG)
            .build()
        runCatching {
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                PERIODIC_WORK_NAME,
                ExistingPeriodicWorkPolicy.UPDATE,
                request
            )
        }
    }

    fun cancelPeriodicSmartDownloads() {
        runCatching {
            WorkManager.getInstance(context).cancelUniqueWork(PERIODIC_WORK_NAME)
        }
    }

    fun triggerSmartDownloadNow() {
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()
        val request = OneTimeWorkRequestBuilder<SmartDownloadWorker>()
            .setConstraints(constraints)
            .addTag(WORK_TAG)
            .build()
        runCatching {
            WorkManager.getInstance(context).enqueueUniqueWork(
                IMMEDIATE_WORK_NAME,
                ExistingWorkPolicy.REPLACE,
                request
            )
        }
    }

    companion object {
        private const val PREFS_NAME = "myplayer_smart_downloads"
        private const val KEY_OFFLINE_MODE = "offline_mode_enabled"
        private const val KEY_SMART_DOWNLOADS = "smart_downloads_enabled"
        private const val KEY_SMART_LIMIT = "smart_download_limit"
        private const val KEY_AUTO_SYNC_PLAYLISTS = "auto_sync_playlists"
        private const val PERIODIC_WORK_NAME = "myplayer_smart_downloads_periodic"
        private const val IMMEDIATE_WORK_NAME = "myplayer_smart_downloads_now"
        private const val WORK_TAG = "smart_download"
    }
}
