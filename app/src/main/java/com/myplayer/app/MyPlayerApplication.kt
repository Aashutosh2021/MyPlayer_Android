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
import javax.inject.Provider

@HiltAndroidApp
class MyPlayerApplication : Application(), Configuration.Provider, ImageLoaderFactory {

    @Inject lateinit var workerFactory: HiltWorkerFactory

    // Phase 15: Security Manager — injected by Hilt after the component graph is ready
    @Inject lateinit var securityManager: SecurityManager

    // Dedicated Artwork Engine repository provider for Coil
    @Inject lateinit var artworkRepositoryProvider: Provider<ArtworkRepository>

    // Eagerly attach Audio Lab DSP bridge at startup so MixerCard, 3D Stage, and FX controls
    // are immediately available even before MusicService / ExoPlayer starts playback.
    @Inject lateinit var audioFxService: com.myplayer.app.myplayerfx.AudioFxService
    @Inject lateinit var masterAudioDspProcessor: com.myplayer.app.playback.dsp.MasterAudioDspProcessor
    @Inject lateinit var mixerStore: com.myplayer.app.myplayerfx.mixer.MixerStore

    override fun onCreate() {
        super.onCreate()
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

        // Background update checking
        UpdateCheckScheduler.schedulePeriodicCheck(this)

        // Revive an interrupted sequential redownload queue (from a backup restore).
        RedownloadQueueWorker.resumeIfPending(this)
    }

    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder()
            .setWorkerFactory(workerFactory)
            .setMinimumLoggingLevel(Log.INFO)
            .build()

    override fun newImageLoader(): ImageLoader {
        return ImageLoader.Builder(this)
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
                coil.disk.DiskCache.Builder()
                    .directory(cacheDir.resolve("image_cache"))
                    .maxSizeBytes(100L * 1024 * 1024) // 100 MB disk cache
                    .build()
            }
            .allowHardware(true)
            .respectCacheHeaders(false)
            .build()
    }
}