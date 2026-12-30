package com.myplayer.app.di

import android.content.Context
import androidx.media3.common.util.UnstableApi
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.cache.LeastRecentlyUsedCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import java.io.File
import javax.inject.Singleton

@UnstableApi
@Module
@InstallIn(SingletonComponent::class)
object CacheModule {

    private const val MIN_DISABLED_CACHE_BYTES = 1L * 1024L * 1024L // 1 MB safe floor when cache is disabled

    @Provides
    @Singleton
    fun provideSimpleCache(@ApplicationContext context: Context): SimpleCache {
        com.myplayer.app.data.preferences.StudioRuntimeBridge.initFromPrefs(context)
        val studio = com.myplayer.app.data.preferences.StudioRuntimeBridge.snapshot
        val maxBytes = if (studio.enableSongCache) {
            studio.maxSongCacheSizeMb.coerceIn(64, 8192).toLong() * 1024L * 1024L
        } else {
            MIN_DISABLED_CACHE_BYTES
        }
        val cacheDir = File(context.cacheDir, "audio_streams")
        return SimpleCache(
            cacheDir,
            LeastRecentlyUsedCacheEvictor(maxBytes),
            StandaloneDatabaseProvider(context)
        )
    }
}
