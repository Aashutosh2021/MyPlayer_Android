package com.myplayer.app

import android.app.Application
import dagger.hilt.android.HiltAndroidApp
import android.util.Log
import androidx.hilt.work.HiltWorkerFactory
import androidx.work.*
import javax.inject.Inject

import coil.ImageLoader
import coil.ImageLoaderFactory
import com.myplayer.app.security.SecurityManager
import com.myplayer.app.util.AudioAlbumArtFetcher

import com.myplayer.app.data.artwork.ArtworkRepository
import com.myplayer.app.data.backup.RedownloadQueueWorker
import com.myplayer.app.data.artwork.coil.ArtworkFetcher
import com.myplayer.app.data.update.UpdateCheckScheduler
import kotlinx.coroutines.launch
import javax.inject.Provider

@HiltAndroidApp
class MyPlayerApplication : Application(), Configuration.Provider, ImageLoaderFactory {

    @Inject lateinit var workerFactory: HiltWorkerFactory

    // Phase 15: Security Manager — injected by Hilt after the component graph is ready
    @Inject lateinit var securityManager: SecurityManager

    // Dedicated Artwork Engine repository provider for Coil
    @Inject lateinit var artworkRepositoryProvider: Provider<ArtworkRepository>
    @Inject lateinit var okHttpClientProvider: Provider<okhttp3.OkHttpClient>

    // Eagerly attach Audio Lab DSP bridge at startup so MixerCard, 3D Stage, and FX controls
    // are immediately available even before MusicService / ExoPlayer starts playback.
    @Inject lateinit var audioFxService: com.myplayer.app.myplayerfx.AudioFxService
    @Inject lateinit var masterAudioDspProcessor: com.myplayer.app.playback.dsp.MasterAudioDspProcessor
    @Inject lateinit var mixerStore: com.myplayer.app.myplayerfx.mixer.MixerStore

    private val appInitScope = kotlinx.coroutines.CoroutineScope(
        kotlinx.coroutines.SupervisorJob() + kotlinx.coroutines.Dispatchers.IO
    )

    override fun onCreate() {
        super.onCreate()
        // Initialize Studio runtime preferences synchronously before telemetry, Coil, or DI reads limits
        com.myplayer.app.data.preferences.StudioRuntimeBridge.initFromPrefs(this)
        // Initialize self-hosted Vercel + Neon crash & non-fatal telemetry first
        com.myplayer.app.telemetry.MyPlayerTelemetry.init(this)

        // NewPipe is initialized inside InnertubeApi (injected singleton),
        // ensuring it receives the correct Hilt-provided OkHttpClient.

        // Phase 15: Initialize security checks asynchronously.
        // All checks run on Dispatchers.IO — this DOES NOT block the main thread.
        // Observe securityManager.securityStatus from MainActivity for results.
        securityManager.initialize()

        // Attach Audio FX Lab bridge eagerly so Mixer & 3D Stage work immediately before playback
        com.myplayer.app.ui.myplayer.MyPlayerAudioFxDspBridge.attach(
            fx = audioFxService,
            dsp = masterAudioDspProcessor,
            mixer = mixerStore,
            context = this
        )

        // Defer WorkManager scheduling off the main thread so first frame renders without binder/SQLite stalls.
        appInitScope.launch {
            UpdateCheckScheduler.schedulePeriodicCheck(this@MyPlayerApplication)
            RedownloadQueueWorker.resumeIfPending(this@MyPlayerApplication)
        }
    }

    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder()
            .setWorkerFactory(workerFactory)
            .setMinimumLoggingLevel(Log.INFO)
            .build()

    override fun newImageLoader(): ImageLoader {
        return ImageLoader.Builder(this)
            .okHttpClient { okHttpClientProvider.get() }
            .components {
                add(AudioAlbumArtFetcher.Factory(this@MyPlayerApplication))
                add(ArtworkFetcher.Factory(artworkRepositoryProvider))
            }
            .memoryCache {
                coil.memory.MemoryCache.Builder(this)
                    .maxSizePercent(0.25)
                    .build()
            }
            .diskCache {
                val imageCacheMb = com.myplayer.app.data.preferences.StudioRuntimeBridge.snapshot
                    .maxImageCacheSizeMb.coerceIn(32, 2048)
                coil.disk.DiskCache.Builder()
                    .directory(cacheDir.resolve("image_cache"))
                    .maxSizeBytes(imageCacheMb.toLong() * 1024L * 1024L)
                    .build()
            }
            .allowHardware(true)
            .respectCacheHeaders(false)
            .build()
    }
}