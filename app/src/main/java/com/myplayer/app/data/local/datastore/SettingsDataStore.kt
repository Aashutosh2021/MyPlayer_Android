package com.myplayer.app.data.local.datastore

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.*
import androidx.datastore.preferences.preferencesDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "app_settings")

@Singleton
open class SettingsDataStore internal constructor(
    context: Context?,
    @Suppress("UNUSED_PARAMETER") isTest: Boolean
) {
    @Inject
    constructor(@ApplicationContext context: Context) : this(context, false)

    constructor() : this(null, true)

    private val dataStore = context?.dataStore

    companion object {
        val AUTOPLAY_ENABLED = booleanPreferencesKey("autoplay_enabled")
        val USER_NAME = stringPreferencesKey("user_display_name")
        val DARK_MODE = booleanPreferencesKey("dark_mode_enabled")
        val UI_THEME = stringPreferencesKey("app_ui_theme")
        val CRIMSON_PALETTE = stringPreferencesKey("crimson_custom_palette")
        val ZERO_VOLUME_AUTO_PAUSE = booleanPreferencesKey("zero_volume_auto_pause")
        val RESUME_ON_BT_CONNECT = booleanPreferencesKey("resume_on_bt_connect")
        val SLEEP_TIMER_FADE_SECONDS = intPreferencesKey("sleep_timer_fade_seconds")
        val SLEEP_TIMER_STOP_AFTER_SONG = booleanPreferencesKey("sleep_timer_stop_after_song")
        val SLEEP_TIMER_SCHEDULE_ENABLED = booleanPreferencesKey("sleep_timer_schedule_enabled")
        val SLEEP_TIMER_SCHEDULE_MODE = stringPreferencesKey("sleep_timer_schedule_mode")
        val SLEEP_TIMER_SCHEDULE_TIME = stringPreferencesKey("sleep_timer_schedule_time")
        val SLEEP_TIMER_SCHEDULE_MINUTES = intPreferencesKey("sleep_timer_schedule_minutes")
    }

    open val isAutoplayEnabled: Flow<Boolean> = dataStore?.data?.map { preferences ->
        preferences[AUTOPLAY_ENABLED] ?: true
    } ?: kotlinx.coroutines.flow.flowOf(true)

    suspend fun setAutoplayEnabled(enabled: Boolean) {
        dataStore?.edit { preferences ->
            preferences[AUTOPLAY_ENABLED] = enabled
        }
    }

    val userName: Flow<String> = dataStore?.data?.map { preferences ->
        preferences[USER_NAME] ?: ""
    } ?: kotlinx.coroutines.flow.flowOf("")

    suspend fun setUserName(name: String) {
        dataStore?.edit { preferences ->
            preferences[USER_NAME] = name.trim().ifBlank { "User" }
        }
    }

    open val isDarkMode: Flow<Boolean> = dataStore?.data?.map { preferences ->
        preferences[DARK_MODE] ?: true
    } ?: kotlinx.coroutines.flow.flowOf(true)

    suspend fun setDarkMode(enabled: Boolean) {
        dataStore?.edit { preferences ->
            preferences[DARK_MODE] = enabled
        }
    }

    open val uiThemeKey: Flow<String> = dataStore?.data?.map { preferences ->
        preferences[UI_THEME] ?: "original"
    } ?: kotlinx.coroutines.flow.flowOf("original")

    suspend fun setUiThemeKey(key: String) {
        dataStore?.edit { preferences ->
            preferences[UI_THEME] = key
        }
    }

    open val crimsonPaletteSerialized: Flow<String> = dataStore?.data?.map { preferences ->
        preferences[CRIMSON_PALETTE] ?: ""
    } ?: kotlinx.coroutines.flow.flowOf("")

    suspend fun setCrimsonPaletteSerialized(serialized: String) {
        dataStore?.edit { preferences ->
            preferences[CRIMSON_PALETTE] = serialized
        }
    }

    open val zeroVolumeAutoPause: Flow<Boolean> = dataStore?.data?.map { preferences ->
        preferences[ZERO_VOLUME_AUTO_PAUSE] ?: false
    } ?: kotlinx.coroutines.flow.flowOf(false)

    suspend fun setZeroVolumeAutoPause(enabled: Boolean) {
        dataStore?.edit { preferences -> preferences[ZERO_VOLUME_AUTO_PAUSE] = enabled }
    }

    open val resumeOnBluetoothConnect: Flow<Boolean> = dataStore?.data?.map { preferences ->
        preferences[RESUME_ON_BT_CONNECT] ?: false
    } ?: kotlinx.coroutines.flow.flowOf(false)

    suspend fun setResumeOnBluetoothConnect(enabled: Boolean) {
        dataStore?.edit { preferences -> preferences[RESUME_ON_BT_CONNECT] = enabled }
    }

    open val sleepTimerFadeSeconds: Flow<Int> = dataStore?.data?.map { preferences ->
        (preferences[SLEEP_TIMER_FADE_SECONDS] ?: 45).coerceIn(0, 60)
    } ?: kotlinx.coroutines.flow.flowOf(45)

    suspend fun setSleepTimerFadeSeconds(seconds: Int) {
        dataStore?.edit { preferences -> preferences[SLEEP_TIMER_FADE_SECONDS] = seconds.coerceIn(0, 60) }
    }

    open val sleepTimerStopAfterSong: Flow<Boolean> = dataStore?.data?.map { preferences ->
        preferences[SLEEP_TIMER_STOP_AFTER_SONG] ?: false
    } ?: kotlinx.coroutines.flow.flowOf(false)

    suspend fun setSleepTimerStopAfterSong(enabled: Boolean) {
        dataStore?.edit { preferences -> preferences[SLEEP_TIMER_STOP_AFTER_SONG] = enabled }
    }

    open val sleepTimerScheduleEnabled: Flow<Boolean> = dataStore?.data?.map { preferences ->
        preferences[SLEEP_TIMER_SCHEDULE_ENABLED] ?: false
    } ?: kotlinx.coroutines.flow.flowOf(false)

    suspend fun setSleepTimerScheduleEnabled(enabled: Boolean) {
        dataStore?.edit { preferences -> preferences[SLEEP_TIMER_SCHEDULE_ENABLED] = enabled }
    }

    open val sleepTimerScheduleMode: Flow<String> = dataStore?.data?.map { preferences ->
        preferences[SLEEP_TIMER_SCHEDULE_MODE] ?: "daily"
    } ?: kotlinx.coroutines.flow.flowOf("daily")

    suspend fun setSleepTimerScheduleMode(mode: String) {
        dataStore?.edit { preferences -> preferences[SLEEP_TIMER_SCHEDULE_MODE] = mode }
    }

    open val sleepTimerScheduleTime: Flow<String> = dataStore?.data?.map { preferences ->
        preferences[SLEEP_TIMER_SCHEDULE_TIME] ?: "22:30"
    } ?: kotlinx.coroutines.flow.flowOf("22:30")

    suspend fun setSleepTimerScheduleTime(timeHHmm: String) {
        dataStore?.edit { preferences -> preferences[SLEEP_TIMER_SCHEDULE_TIME] = timeHHmm }
    }

    open val sleepTimerScheduleMinutes: Flow<Int> = dataStore?.data?.map { preferences ->
        (preferences[SLEEP_TIMER_SCHEDULE_MINUTES] ?: 30).coerceIn(5, 180)
    } ?: kotlinx.coroutines.flow.flowOf(30)

    suspend fun setSleepTimerScheduleMinutes(minutes: Int) {
        dataStore?.edit { preferences -> preferences[SLEEP_TIMER_SCHEDULE_MINUTES] = minutes.coerceIn(5, 180) }
    }
}