package com.myplayer.app.stems.engine

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.util.Log
import androidx.core.app.NotificationCompat
import com.myplayer.app.MainActivity
import com.myplayer.app.stems.data.StemAudioDecoder
import com.myplayer.app.stems.data.StemCacheManager
import com.myplayer.app.stems.data.StemModelDownloader
import com.myplayer.app.stems.model.SeparatedStemTrack
import com.myplayer.app.stems.model.StemModelTier
import com.myplayer.app.stems.model.StemSeparationState
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Shared singleton state holder bridging [StemSeparationService] and the Compose UI.
 */
@Singleton
class StemSeparationCoordinator @Inject constructor() {
    private val _state = MutableStateFlow<StemSeparationState>(StemSeparationState.Idle)
    val state: StateFlow<StemSeparationState> = _state.asStateFlow()

    internal fun updateState(next: StemSeparationState) {
        _state.value = next
    }

    fun reset() {
        _state.value = StemSeparationState.Idle
    }
}

/**
 * Foreground service executing on-device 4-Stem Separation safely in the background
 * with wake-lock protection, streaming disk-backed OLA inference, and cancellation support.
 */
@AndroidEntryPoint
class StemSeparationService : Service() {

    companion object {
        private const val TAG = "StemSeparationService"
        private const val CHANNEL_ID = "myplayer_stem_separation"
        private const val NOTIFICATION_ID = 7204
        private const val NOTIFICATION_DONE_ID = 7205

        const val ACTION_START = "com.myplayer.app.stems.ACTION_START"
        const val ACTION_CANCEL = "com.myplayer.app.stems.ACTION_CANCEL"

        const val EXTRA_TRACK_ID = "extra_track_id"
        const val EXTRA_TITLE = "extra_title"
        const val EXTRA_ARTIST = "extra_artist"
        const val EXTRA_SOURCE_URI = "extra_source_uri"
        const val EXTRA_MODEL_TIER = "extra_model_tier"

        fun startSeparation(
            context: Context,
            trackId: String,
            title: String,
            artist: String,
            sourceUri: String,
            tier: StemModelTier
        ) {
            val intent = Intent(context, StemSeparationService::class.java).apply {
                action = ACTION_START
                putExtra(EXTRA_TRACK_ID, trackId)
                putExtra(EXTRA_TITLE, title)
                putExtra(EXTRA_ARTIST, artist)
                putExtra(EXTRA_SOURCE_URI, sourceUri)
                putExtra(EXTRA_MODEL_TIER, tier.id)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun cancelSeparation(context: Context) {
            val intent = Intent(context, StemSeparationService::class.java).apply {
                action = ACTION_CANCEL
            }
            runCatching { context.startService(intent) }
        }
    }

    @Inject lateinit var coordinator: StemSeparationCoordinator
    @Inject lateinit var modelDownloader: StemModelDownloader
    @Inject lateinit var onnxSeparator: OnnxStemSeparator
    @Inject lateinit var cacheManager: StemCacheManager

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var activeJob: Job? = null
    private var wakeLock: PowerManager.WakeLock? = null

    override fun onCreate() {
        super.onCreate()
        ensureNotificationChannel()
        val pm = getSystemService(Context.POWER_SERVICE) as? PowerManager
        wakeLock = pm?.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "MyPlayer:StemSeparationWakeLock")?.apply {
            setReferenceCounted(false)
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_CANCEL -> {
                activeJob?.cancel()
                activeJob = null
                coordinator.reset()
                stopSelfSafely()
                return START_NOT_STICKY
            }

            ACTION_START -> {
                val trackId = intent.getStringExtra(EXTRA_TRACK_ID).orEmpty()
                val title = intent.getStringExtra(EXTRA_TITLE).orEmpty().ifBlank { "Track" }
                val artist = intent.getStringExtra(EXTRA_ARTIST).orEmpty()
                val sourceUri = intent.getStringExtra(EXTRA_SOURCE_URI).orEmpty()
                val tierId = intent.getStringExtra(EXTRA_MODEL_TIER)
                val tier = StemModelTier.entries.firstOrNull { it.id == tierId }
                    ?: modelDownloader.recommendedTier()

                if (trackId.isBlank() || sourceUri.isBlank()) {
                    coordinator.updateState(StemSeparationState.Error("Cannot access audio stream for this track"))
                    stopSelfSafely()
                    return START_NOT_STICKY
                }

                startForegroundCompat(buildProgressNotification("Preparing AI Stems...", title, 0))
                runPipeline(trackId, title, artist, sourceUri, tier)
            }
        }
        return START_NOT_STICKY
    }

    private fun runPipeline(
        trackId: String,
        title: String,
        artist: String,
        sourceUri: String,
        tier: StemModelTier
    ) {
        activeJob?.cancel()
        activeJob = serviceScope.launch {
            var decodedPcmFile: StemAudioDecoder.DecodedPcmFile? = null
            try {
                if (wakeLock?.isHeld == false) {
                    wakeLock?.acquire(20 * 60 * 1000L)
                }

                // 0. Check persistent stem storage first (0ms instant load by ID or Title/Artist)
                cacheManager.findCachedTrack(trackId, title, artist)?.let { cached ->
                    cacheManager.setLastCompletedTrackId(cached.trackId)
                    coordinator.updateState(StemSeparationState.Ready(cached))
                    stopSelfSafely()
                    return@launch
                }

                // 1. Per-tier RAM safety check
                val availRamMb = modelDownloader.getAvailableRamMb()
                val minRequiredFreeMb = when (tier) {
                    StemModelTier.LITE_4GB -> 350
                    StemModelTier.BALANCED_6GB -> 850
                    StemModelTier.PRO_6GB_PLUS -> 1100
                }
                if (availRamMb < minRequiredFreeMb) {
                    val hint = if (tier != StemModelTier.LITE_4GB) {
                        " Switch to Lite 4-Stem (Compact) or close background apps."
                    } else {
                        " Close background apps and try again."
                    }
                    coordinator.updateState(
                        StemSeparationState.Error(
                            "Low free RAM (${availRamMb} MB available; ${tier.title} needs ~${minRequiredFreeMb} MB).$hint"
                        )
                    )
                    stopSelfSafely()
                    return@launch
                }

                // 2. Ensure ONNX model is downloaded & verified on disk
                val modelFile = modelDownloader.ensureModelDownloaded(tier) { p ->
                    coordinator.updateState(StemSeparationState.DownloadingModel(tier, p))
                    updateNotification("Downloading ${tier.title}...", "${(p * 100).toInt()}%", (p * 100).toInt())
                }

                // 3. Stream-decode source audio to disk-backed 44.1 kHz Stereo Float32 PCM (< 2 MB heap)
                coordinator.updateState(StemSeparationState.Decoding(title, 0f))
                updateNotification("Decoding audio...", title, 8)
                val pcmFile = StemAudioDecoder.decodeToStereoPcmFile(
                    context = applicationContext,
                    sourcePathOrUri = sourceUri,
                    targetSampleRateHz = tier.sampleRateHz
                ) { p ->
                    coordinator.updateState(StemSeparationState.Decoding(title, p))
                }
                decodedPcmFile = pcmFile

                // 4. Streaming disk-backed OLA 4-stem ONNX inference directly into 4 WAV files
                runCatching { System.gc() }
                coordinator.updateState(StemSeparationState.Separating(title, 0, 0, 0f))
                updateNotification("Loading AI Stem Engine...", title, 12)
                val outDir = cacheManager.trackDir(trackId)
                val freshAvailRamMb = modelDownloader.getAvailableRamMb()
                val separated = onnxSeparator.separateToWavFiles(
                    modelFile = modelFile,
                    tier = tier,
                    decodedPcm = pcmFile,
                    outputDir = outDir,
                    availRamMb = freshAvailRamMb
                ) { done, total ->
                    val frac = if (total > 0) done.toFloat() / total.toFloat() else 0f
                    coordinator.updateState(StemSeparationState.Separating(title, done, total, frac))
                    updateNotification(
                        if (done == 0) "Loading AI Stem Engine..." else "Separating 4 Stems ($done/$total)...",
                        title,
                        (12 + frac * 84).toInt().coerceIn(12, 96)
                    )
                }

                // 5. Commit LRU cache metadata & transition to Ready
                coordinator.updateState(StemSeparationState.SavingStems(title, 1f))
                updateNotification("Finalizing isolated stems...", title, 98)

                val track = SeparatedStemTrack(
                    trackId = trackId,
                    title = title,
                    artist = artist,
                    durationMs = separated.durationMs,
                    sampleRateHz = separated.sampleRateHz,
                    stemFiles = separated.stemFiles
                )
                cacheManager.saveMetadata(track)
                coordinator.updateState(StemSeparationState.Ready(track))
                postCompletionNotification(title)
            } catch (_: CancellationException) {
                Log.i(TAG, "Stem separation cancelled by user")
                coordinator.reset()
            } catch (oom: OutOfMemoryError) {
                Log.e(TAG, "OOM during stem separation", oom)
                val suggestion = if (tier != StemModelTier.LITE_4GB) {
                    "Switch to Lite 4-Stem (Compact ~91 MB) for low-memory separation."
                } else {
                    "Close background apps to free memory and try again."
                }
                coordinator.updateState(
                    StemSeparationState.Error("Not enough free memory for ${tier.title}. $suggestion")
                )
            } catch (t: Throwable) {
                Log.e(TAG, "Stem separation failed", t)
                coordinator.updateState(
                    StemSeparationState.Error(t.message ?: "Stem separation failed on this device")
                )
            } finally {
                runCatching { decodedPcmFile?.close() }
                runCatching { System.gc() }
                stopSelfSafely()
            }
        }
    }

    private fun startForegroundCompat(notification: Notification) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun updateNotification(title: String, text: String, progressPercent: Int) {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        nm.notify(NOTIFICATION_ID, buildProgressNotification(title, text, progressPercent))
    }

    private fun postCompletionNotification(songTitle: String) {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra("action_url", "myplayer://stems")
        }
        val openPi = PendingIntent.getActivity(
            this, 2, openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val doneNotif = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_media_play)
            .setContentTitle("4 Stems Ready — $songTitle")
            .setContentText("Saved permanently on your phone. Tap to open Stem Studio.")
            .setAutoCancel(true)
            .setOngoing(false)
            .setContentIntent(openPi)
            .build()
        nm.notify(NOTIFICATION_DONE_ID, doneNotif)
    }

    private fun buildProgressNotification(title: String, text: String, progressPercent: Int): Notification {
        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra("action_url", "myplayer://stems")
        }
        val openPi = PendingIntent.getActivity(
            this, 0, openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val cancelIntent = Intent(this, StemSeparationService::class.java).apply {
            action = ACTION_CANCEL
        }
        val cancelPi = PendingIntent.getService(
            this, 1, cancelIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_media_play)
            .setContentTitle(title)
            .setContentText(text)
            .setOnlyAlertOnce(true)
            .setOngoing(true)
            .setProgress(100, progressPercent.coerceIn(0, 100), progressPercent <= 0)
            .setContentIntent(openPi)
            .addAction(android.R.drawable.ic_menu_close_clear_cancel, "Cancel", cancelPi)
            .build()
    }

    private fun ensureNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            val channel = NotificationChannel(
                CHANNEL_ID,
                "On-Device AI Stem Separation",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Shows progress while isolating Vocals, Drums, Bass, and Music on-device"
            }
            nm.createNotificationChannel(channel)
        }
    }

    private fun stopSelfSafely() {
        if (wakeLock?.isHeld == true) runCatching { wakeLock?.release() }
        runCatching { stopForeground(STOP_FOREGROUND_REMOVE) }
        stopSelf()
    }

    override fun onDestroy() {
        activeJob?.cancel()
        serviceScope.cancel()
        if (wakeLock?.isHeld == true) runCatching { wakeLock?.release() }
        super.onDestroy()
    }
}
