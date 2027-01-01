package com.myplayer.app.playback

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.wifi.WifiManager
import android.os.Build
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.common.MediaMetadata
import androidx.media3.session.LibraryResult
import androidx.media3.session.MediaLibraryService
import androidx.media3.session.MediaSession
import com.google.common.collect.ImmutableList
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.SettableFuture
import com.google.common.util.concurrent.ListenableFuture
import com.myplayer.app.data.preferences.AudioPlaybackState
import com.myplayer.app.data.preferences.AudioPlaybackStore
import com.myplayer.app.data.preferences.AudioSettingsRepository
import com.myplayer.app.playback.dsp.LastWaveDspAudioProcessor
import com.myplayer.app.playback.dsp.MasterAudioDspProcessor
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import javax.inject.Inject

@AndroidEntryPoint
class MusicService : MediaLibraryService() {

    @Inject
    lateinit var deckFactory: com.myplayer.app.di.MyPlayerDeckFactory

    lateinit var player: ExoPlayer

    @Inject
    lateinit var audioAttributes: AudioAttributes

    @Inject
    lateinit var playbackStateManager: PlaybackStateManager

    @Inject
    lateinit var playbackEventBus: PlaybackEventBus

    @Inject
    lateinit var audioSettingsRepository: AudioSettingsRepository

    @Inject
    lateinit var lastWaveDspProcessor: LastWaveDspAudioProcessor

    @Inject
    lateinit var audioPlaybackStore: AudioPlaybackStore

    @Inject
    lateinit var audioFeatureManagers: AudioFeatureManagers

    @Inject
    lateinit var musicHapticsController: com.myplayer.app.playback.haptics.MusicHapticsController

    @Inject
    lateinit var masterAudioDspProcessor: MasterAudioDspProcessor
    @Inject
    lateinit var cacheDataSourceFactory: androidx.media3.datasource.cache.CacheDataSource.Factory
    @Inject
    lateinit var sponsorBlockManager: com.myplayer.app.data.sponsorblock.SponsorBlockManager
    @Inject
    lateinit var bitPerfectUsbController: BitPerfectUsbController
    @Inject
    lateinit var audioOutputRouterManager: AudioOutputRouterManager
    @Inject
    lateinit var audioFx: com.myplayer.app.myplayerfx.AudioFxService
    @Inject
    lateinit var mixerStore: com.myplayer.app.myplayerfx.mixer.MixerStore
    @Inject
    lateinit var settingsDataStore: com.myplayer.app.data.local.datastore.SettingsDataStore
    @Inject
    lateinit var sleepTimerManager: SleepTimerManager
    @Inject
    lateinit var bluetoothAudioMonitor: BluetoothAudioMonitor
    @Inject
    lateinit var localCastManager: com.myplayer.app.cast.LocalCastManager
    @Inject
    lateinit var playedSongHistoryDao: com.myplayer.app.data.local.dao.PlayedSongHistoryDao
    @Inject
    lateinit var downloadedSongDao: com.myplayer.app.data.local.dao.DownloadedSongDao
    @Inject
    lateinit var songDao: com.myplayer.app.data.local.dao.SongDao
    @Inject
    lateinit var favoriteDao: com.myplayer.app.data.local.dao.FavoriteDao
    @Inject
    lateinit var playlistDao: dagger.Lazy<com.myplayer.app.data.local.dao.PlaylistDao>

    @Volatile private var currentAudioPlaybackState = AudioPlaybackState()
    @Volatile private var currentAudioConfig: com.myplayer.app.data.preferences.AudioPlaybackConfig? = null
    @Volatile private var desiredPlaybackParameters = androidx.media3.common.PlaybackParameters.DEFAULT
    @Volatile private var zeroVolumeAutoPauseEnabled = false
    @Volatile private var lastAppliedStudioSpatial = com.myplayer.app.data.preferences.StudioSpatialSound.OFF
    @Volatile private var lastAppliedSkipSilence: Boolean? = null
    @Volatile private var lastAppliedOffloadMode: Int? = null
    @Volatile private var lastAppliedPlaybackParams: androidx.media3.common.PlaybackParameters? = null
    @Volatile private var lastAppliedLoudnessEnabled: Boolean? = null
    @Volatile private var lastAppliedLoudnessMb: Int? = null
    @Volatile private var lastAppliedIgnoreFocus: Boolean? = null
    @Volatile private var lastAppliedSystemFxSessionId: Int = C.AUDIO_SESSION_ID_UNSET
    @Volatile private var lastAppliedAllowSystemFx: Boolean? = null
    private var transientFocusRecoveryJob: kotlinx.coroutines.Job? = null
    private var studioPrefsListener: android.content.SharedPreferences.OnSharedPreferenceChangeListener? = null
    @Volatile private var sleepFadeSeconds = 45
    @Volatile private var sleepStopAfterSong = false
    @Volatile private var sleepScheduleEnabled = false
    @Volatile private var sleepScheduleMode = "daily"
    @Volatile private var sleepScheduleTime = "22:30"
    @Volatile private var sleepScheduleMinutes = 30
    private var zeroVolumeObserver: ZeroVolumePlaybackObserver? = null

    private fun isStrictDirectPath(
        state: AudioPlaybackState,
        dacConnected: Boolean,
    ): Boolean {
        val tier = bitPerfectUsbController.status.value.activeTier
        return ((state.bitPerfectMode || state.usbExclusiveOutput) && dacConnected) ||
            (state.internalDirectOutput && tier == UsbOutputTier.AAUDIO_EXCLUSIVE)
    }

    private fun applyBitPerfectAndFxPolicy(
        state: AudioPlaybackState,
        dacConnected: Boolean,
        loudnessConfig: com.myplayer.app.data.preferences.AudioPlaybackConfig? = currentAudioConfig
    ) {
        val studio = com.myplayer.app.data.preferences.StudioRuntimeBridge.snapshot
        val strictDirectRoute = isStrictDirectPath(state, dacConnected)
        // Apply Studio spatial preset cleanly without clobbering manual Audio FX Lab tweaks.
        if (studio.spatialSound != lastAppliedStudioSpatial) {
            val prev = lastAppliedStudioSpatial
            lastAppliedStudioSpatial = studio.spatialSound
            when (studio.spatialSound) {
                com.myplayer.app.data.preferences.StudioSpatialSound.SURROUND -> {
                    audioFx.spatial = audioFx.spatial.copy(
                        enabled = true,
                        surround = true,
                        atmosMode = com.myplayer.app.myplayerfx.audio.DolbyAtmosMode.STUDIO_7_1_4
                    )
                }
                com.myplayer.app.data.preferences.StudioSpatialSound.ORBIT -> {
                    audioFx.spatial = audioFx.spatial.copy(
                        enabled = true,
                        surround = true,
                        atmosMode = com.myplayer.app.myplayerfx.audio.DolbyAtmosMode.APPLE_VOCAL_360
                    )
                }
                com.myplayer.app.data.preferences.StudioSpatialSound.OFF -> {
                    if (prev != com.myplayer.app.data.preferences.StudioSpatialSound.OFF) {
                        audioFx.spatial = audioFx.spatial.copy(enabled = false, surround = false)
                    }
                }
            }
        }
        // Only bypass in-app DSP stages when no Audio FX Lab / EQ stages are turned on by the user!
        // As soon as the user enables 8D/16D/Band Split, EQ, Spatial, Dolby Atmos, Reverb, Stage,
        // Loudness, or Mixer, live DSP runs even onto USB DAC / Direct USB / AAudio Exclusive outputs.
        val anyInAppFxActive = audioFx.hasActiveFx(mixerStore.active) || masterAudioDspProcessor.hasActiveDsp
        val isPureBitPerfect = strictDirectRoute && !anyInAppFxActive
        masterAudioDspProcessor.updateState(state, bitPerfectActive = isPureBitPerfect)
        lastWaveDspProcessor.setBitPerfectBypass(isPureBitPerfect)
        audioFx.bitPerfectBypass = isPureBitPerfect
        musicHapticsController.setUsbExclusiveModeActive(isPureBitPerfect)
        audioFx.hardwareVolumeBypass = !state.softwareVolumeUsb && dacConnected
        val allowSystemFx = state.systemAudioEffects &&
            !audioOutputRouterManager.isSplitRoutingActive &&
            !strictDirectRoute
        if (::player.isInitialized) {
            val sessionId = player.audioSessionId
            if (sessionId > 0 && (sessionId != lastAppliedSystemFxSessionId || allowSystemFx != lastAppliedAllowSystemFx)) {
                lastAppliedSystemFxSessionId = sessionId
                lastAppliedAllowSystemFx = allowSystemFx
                audioFeatureManagers.toggleSystemAudioEffects(sessionId, allowSystemFx)
            }
            val handleFocus = audioOutputRouterManager.shouldHandleStandardAudioFocus && !studio.ignoreAudioFocus
            if (lastAppliedIgnoreFocus != studio.ignoreAudioFocus) {
                lastAppliedIgnoreFocus = studio.ignoreAudioFocus
                runCatching {
                    player.setAudioAttributes(audioAttributes, /* handleAudioFocus = */ handleFocus)
                    player.setHandleAudioBecomingNoisy(handleFocus)
                }
            }
            runCatching {
                val wantSkipSilence = (loudnessConfig?.skipSilence ?: false) || studio.skipSilenceInstant
                val effectiveSkipSilence = if (strictDirectRoute) false else wantSkipSilence
                if (effectiveSkipSilence != lastAppliedSkipSilence) {
                    lastAppliedSkipSilence = effectiveSkipSilence
                    player.skipSilenceEnabled = effectiveSkipSilence
                }
                val nonDefaultParams = desiredPlaybackParameters != androidx.media3.common.PlaybackParameters.DEFAULT
                val allowOffload = studio.audioOffload &&
                    !strictDirectRoute &&
                    !anyInAppFxActive &&
                    !effectiveSkipSilence &&
                    !nonDefaultParams
                val offloadMode = if (allowOffload) {
                    androidx.media3.common.TrackSelectionParameters.AudioOffloadPreferences.AUDIO_OFFLOAD_MODE_ENABLED
                } else {
                    androidx.media3.common.TrackSelectionParameters.AudioOffloadPreferences.AUDIO_OFFLOAD_MODE_DISABLED
                }
                if (offloadMode != lastAppliedOffloadMode) {
                    lastAppliedOffloadMode = offloadMode
                    val offloadPrefs = androidx.media3.common.TrackSelectionParameters.AudioOffloadPreferences.Builder()
                        .setAudioOffloadMode(offloadMode)
                        .build()
                    player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
                        .setAudioOffloadPreferences(offloadPrefs)
                        .build()
                }
                val effectiveParams = if (strictDirectRoute) {
                    androidx.media3.common.PlaybackParameters.DEFAULT
                } else {
                    desiredPlaybackParameters
                }
                if (effectiveParams != lastAppliedPlaybackParams) {
                    lastAppliedPlaybackParams = effectiveParams
                    player.playbackParameters = effectiveParams
                }
            }
        }
        // 8D Room Reverb is now rendered smoothly in PCM inside Multiband8d16dAudioProcessor
        // so it works identically on USB DACs, Direct USB, Bluetooth, and wired headphones.
        releaseEightDReverb()
        val isPhoneHighRateActive = state.phoneHiResSampleRateHz > 48_000
        val effectiveLoudnessEnabled: Boolean
        val effectiveLoudnessMb: Int
        if (strictDirectRoute || isPhoneHighRateActive) {
            effectiveLoudnessEnabled = false
            effectiveLoudnessMb = 0
        } else {
            val baseNormalize = loudnessConfig?.loudnessNormalize ?: false
            val baseGainMb = loudnessConfig?.loudnessGainMb ?: 0
            val studioGainMb = when (studio.loudnessLevel) {
                com.myplayer.app.data.preferences.StudioLoudnessLevel.AGGRESSIVE -> 550
                com.myplayer.app.data.preferences.StudioLoudnessLevel.LOUD -> 300
                com.myplayer.app.data.preferences.StudioLoudnessLevel.BALANCED -> 0
                com.myplayer.app.data.preferences.StudioLoudnessLevel.QUIET -> 0
            }
            effectiveLoudnessMb = maxOf(baseGainMb, studioGainMb)
            effectiveLoudnessEnabled = (baseNormalize || studioGainMb > 0) && !audioOutputRouterManager.isSplitRoutingActive
        }
        if (effectiveLoudnessEnabled != lastAppliedLoudnessEnabled || effectiveLoudnessMb != lastAppliedLoudnessMb) {
            lastAppliedLoudnessEnabled = effectiveLoudnessEnabled
            lastAppliedLoudnessMb = effectiveLoudnessMb
            updateLoudnessEnhancer(enabled = effectiveLoudnessEnabled, gainMb = effectiveLoudnessMb)
        }
    }

    private var loudnessEnhancer: android.media.audiofx.LoudnessEnhancer? = null
    private var loudnessSessionId: Int = C.AUDIO_SESSION_ID_UNSET
    // Ported from MyPlayer: keeps the outgoing song's LoudnessEnhancer alive on its own
    // audioSessionId until the crossfade finishes so the outgoing track never drops loudness mid-fade!
    private var fadingLoudnessEnhancer: android.media.audiofx.LoudnessEnhancer? = null
    private var eightDReverb: android.media.audiofx.PresetReverb? = null
    private var eightDReverbSessionId: Int = C.AUDIO_SESSION_ID_UNSET

    private val serviceScope = CoroutineScope(Dispatchers.Main + SupervisorJob())

    private var mediaSession: MediaLibrarySession? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private var wifiLock: WifiManager.WifiLock? = null
    private var delayedLockReleaseJob: kotlinx.coroutines.Job? = null
    private var bootstrapCleanupJob: kotlinx.coroutines.Job? = null

    companion object {
        private const val BOOTSTRAP_CHANNEL_ID = "myplayer_playback_bootstrap"
        private const val BOOTSTRAP_NOTIFICATION_ID = 1001
    }

    private fun ensureBootstrapForegroundNotification(): Boolean {
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
                if (nm != null && nm.getNotificationChannel(BOOTSTRAP_CHANNEL_ID) == null) {
                    val channel = NotificationChannel(
                        BOOTSTRAP_CHANNEL_ID,
                        "Playback Service",
                        NotificationManager.IMPORTANCE_LOW
                    ).apply {
                        setShowBadge(false)
                        setSound(null, null)
                        enableVibration(false)
                    }
                    nm.createNotificationChannel(channel)
                }
            }
            val notification = NotificationCompat.Builder(this, BOOTSTRAP_CHANNEL_ID)
                .setSmallIcon(android.R.drawable.ic_media_play)
                .setContentTitle("MyPlayer")
                .setContentText("Preparing playback…")
                .setSilent(true)
                .setOngoing(false)
                .setPriority(NotificationCompat.PRIORITY_LOW)
                .build()
            val fgType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
            } else {
                0
            }
            ServiceCompat.startForeground(this, BOOTSTRAP_NOTIFICATION_ID, notification, fgType)
            true
        } catch (e: Exception) {
            android.util.Log.w("MusicService", "Bootstrap startForeground skipped: ${e.message}")
            false
        }
    }

    private val servicePlayerListener = object : Player.Listener {
        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            super.onMediaItemTransition(mediaItem, reason)
            if (sleepTimerManager.notifySongTransitionOrEnded()) {
                player.pause()
                playbackStateManager.updatePlayingState(false)
                return
            }
            if (!audioFeatureManagers.isCrossfading && !sleepTimerManager.isFading && player.volume < 0.99f) {
                player.volume = 1.0f
            }
        }

        override fun onIsPlayingChanged(isPlaying: Boolean) {
            super.onIsPlayingChanged(isPlaying)
            if (isPlaying && !audioFeatureManagers.isCrossfading && !sleepTimerManager.isFading && player.volume < 0.99f) {
                // Guard against silent-playback volume leak after pause-fade, Doze, or transient ducking
                player.volume = 1.0f
            }
            if (isPlaying) {
                sleepTimerManager.tryArmScheduledTimer(
                    enabled = sleepScheduleEnabled,
                    mode = sleepScheduleMode,
                    startHHmm = sleepScheduleTime,
                    durationMinutes = sleepScheduleMinutes,
                    fadeOutSeconds = sleepFadeSeconds,
                    stopAfterCurrentSong = sleepStopAfterSong,
                    scope = serviceScope,
                    remainingSongMsProvider = {
                        val dur = player.duration
                        val pos = player.currentPosition
                        if (dur > 0L && dur != C.TIME_UNSET) (dur - pos).coerceAtLeast(0L) else -1L
                    },
                    onFadeGainChanged = { gain -> audioFx.sleepTimerGainMultiplier = gain },
                    onTimerEnd = {
                        player.pause()
                        playbackStateManager.updatePlayingState(false)
                    }
                )
            }
            updateServiceLocks(isPlaying || player.playWhenReady)
            musicHapticsController.onIsPlayingChanged(isPlaying, player.volume)
            syncWidgetAndTileSnapshot(isPlaying)
        }

        override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
            super.onPlayWhenReadyChanged(playWhenReady, reason)
            if (!playWhenReady) {
                transientFocusRecoveryJob?.cancel()
                transientFocusRecoveryJob = null
                val reasonLabel = when (reason) {
                    Player.PLAY_WHEN_READY_CHANGE_REASON_AUDIO_FOCUS_LOSS -> "AUDIO_FOCUS_LOSS"
                    Player.PLAY_WHEN_READY_CHANGE_REASON_AUDIO_BECOMING_NOISY -> "AUDIO_BECOMING_NOISY"
                    Player.PLAY_WHEN_READY_CHANGE_REASON_REMOTE -> "REMOTE"
                    Player.PLAY_WHEN_READY_CHANGE_REASON_END_OF_MEDIA_ITEM -> "END_OF_MEDIA_ITEM"
                    else -> null
                }
                if (reasonLabel != null) {
                    android.util.Log.w("MusicService", "Playback paused non-user: reason=$reasonLabel ($reason)")
                }
            }
        }

        override fun onPlaybackSuppressionReasonChanged(playbackSuppressionReason: Int) {
            super.onPlaybackSuppressionReasonChanged(playbackSuppressionReason)
            if (playbackSuppressionReason == Player.PLAYBACK_SUPPRESSION_REASON_NONE) {
                transientFocusRecoveryJob?.cancel()
                transientFocusRecoveryJob = null
                if (player.playWhenReady &&
                    !audioFeatureManagers.isCrossfading &&
                    player.volume < 0.99f
                ) {
                    player.volume = 1.0f
                }
            } else if (playbackSuppressionReason == Player.PLAYBACK_SUPPRESSION_REASON_TRANSIENT_AUDIO_FOCUS_LOSS) {
                transientFocusRecoveryJob?.cancel()
                transientFocusRecoveryJob = serviceScope.launch {
                    delay(15_000L)
                    if (player.playbackSuppressionReason == Player.PLAYBACK_SUPPRESSION_REASON_TRANSIENT_AUDIO_FOCUS_LOSS &&
                        player.playWhenReady
                    ) {
                        val am = getSystemService(Context.AUDIO_SERVICE) as? android.media.AudioManager
                        if (am?.mode == android.media.AudioManager.MODE_NORMAL) {
                            val handleFocus = audioOutputRouterManager.shouldHandleStandardAudioFocus &&
                                !com.myplayer.app.data.preferences.StudioRuntimeBridge.snapshot.ignoreAudioFocus
                            android.util.Log.w("MusicService", "Stuck in TRANSIENT_AUDIO_FOCUS_LOSS >15s while MODE_NORMAL; nudging recovery")
                            runCatching {
                                player.setAudioAttributes(audioAttributes, /* handleAudioFocus = */ handleFocus)
                                player.play()
                            }
                        }
                    }
                }
            }
        }

        override fun onPositionDiscontinuity(
            oldPosition: Player.PositionInfo,
            newPosition: Player.PositionInfo,
            reason: Int
        ) {
            super.onPositionDiscontinuity(oldPosition, newPosition, reason)
            musicHapticsController.onPositionDiscontinuity()
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            super.onPlaybackStateChanged(playbackState)
            if (playbackState == Player.STATE_BUFFERING && player.playWhenReady) {
                playbackStateManager.updateMachineState(PlaybackMachineState.BUFFERING)
            } else if (playbackState == Player.STATE_ENDED && sleepTimerManager.notifySongTransitionOrEnded()) {
                player.pause()
                playbackStateManager.updatePlayingState(false)
            }
            val active = player.playWhenReady &&
                (playbackState == Player.STATE_BUFFERING || playbackState == Player.STATE_READY)
            if (active) {
                acquireLocks()
            }
            updateEightDReverb(
                enabled = com.myplayer.app.ui.myplayer.MyPlayerAudioFxDspBridge.eightDEnabled,
                reverbLevel = com.myplayer.app.ui.myplayer.MyPlayerAudioFxDspBridge.eightDReverbLevel
            )
        }

        override fun onRepeatModeChanged(repeatMode: Int) {
            super.onRepeatModeChanged(repeatMode)
            if (repeatMode == Player.REPEAT_MODE_OFF && playbackStateManager.repeatMode.value == Player.REPEAT_MODE_ALL) {
                return
            }
            getSharedPreferences("playback_preferences", Context.MODE_PRIVATE)
                .edit().putInt("playback_repeat_mode", repeatMode).apply()
            syncWidgetAndTileSnapshot(runCatching { player.isPlaying }.getOrDefault(false))
        }

        override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) {
            super.onShuffleModeEnabledChanged(shuffleModeEnabled)
            getSharedPreferences("playback_preferences", Context.MODE_PRIVATE)
                .edit().putBoolean("playback_shuffle_mode", shuffleModeEnabled).apply()
            syncWidgetAndTileSnapshot(runCatching { player.isPlaying }.getOrDefault(false))
        }

        override fun onAudioSessionIdChanged(audioSessionId: Int) {
            super.onAudioSessionIdChanged(audioSessionId)
            musicHapticsController.onAudioSessionIdChanged(audioSessionId)
            val isBitPerfect = (currentAudioPlaybackState.bitPerfectMode || currentAudioPlaybackState.usbExclusiveOutput) &&
                bitPerfectUsbController.status.value.connected
            val allowSystemFx = currentAudioPlaybackState.systemAudioEffects &&
                !audioOutputRouterManager.isSplitRoutingActive &&
                !isBitPerfect
            lastAppliedSystemFxSessionId = audioSessionId
            lastAppliedAllowSystemFx = allowSystemFx
            audioFeatureManagers.toggleSystemAudioEffects(audioSessionId, allowSystemFx)
            updateEightDReverb(
                enabled = com.myplayer.app.ui.myplayer.MyPlayerAudioFxDspBridge.eightDEnabled,
                reverbLevel = com.myplayer.app.ui.myplayer.MyPlayerAudioFxDspBridge.eightDReverbLevel
            )
            serviceScope.launch {
                val config = audioSettingsRepository.configFlow.firstOrNull()
                if (config != null) {
                    currentAudioConfig = config
                    val en = config.loudnessNormalize && !audioOutputRouterManager.isSplitRoutingActive && !isBitPerfect
                    lastAppliedLoudnessEnabled = en
                    lastAppliedLoudnessMb = config.loudnessGainMb
                    updateLoudnessEnhancer(
                        enabled = en,
                        gainMb = config.loudnessGainMb
                    )
                }
            }
        }
    }

    private val crossfadeHost = object : MyPlayerCrossfadeHost {
        override val activePlayer: ExoPlayer
            get() = this@MusicService.player

        override fun promoteIncomingDeck(incoming: ExoPlayer, outgoing: ExoPlayer) {
            outgoing.removeListener(servicePlayerListener)
            this@MusicService.player = incoming
            incoming.addListener(servicePlayerListener)

            // CRITICAL: Transfer Android AudioFocus synchronously from outgoing to incoming deck,
            // releasing outgoing focus FIRST and respecting ignoreAudioFocus / Separate Sound.
            val studioIgnoreFocus = com.myplayer.app.data.preferences.StudioRuntimeBridge.snapshot.ignoreAudioFocus
            val handleFocus = audioOutputRouterManager.shouldHandleStandardAudioFocus && !studioIgnoreFocus
            runCatching {
                outgoing.setAudioAttributes(audioAttributes, /* handleAudioFocus = */ false)
            }
            runCatching {
                incoming.setAudioAttributes(audioAttributes, /* handleAudioFocus = */ handleFocus)
                incoming.setHandleAudioBecomingNoisy(handleFocus)
            }
            lastAppliedSkipSilence = null
            lastAppliedOffloadMode = null
            lastAppliedPlaybackParams = null
            lastAppliedIgnoreFocus = studioIgnoreFocus

            // Attach SponsorBlock, AudioOutputRouter & BitPerfect USB route to the newly promoted incoming player
            audioOutputRouterManager.attachExoPlayer(incoming, audioAttributes)
            bitPerfectUsbController.registerPlayer(incoming)
            musicHapticsController.bindToPlayer(incoming)
            sponsorBlockManager.attachToPlayer(
                scope = serviceScope,
                player = incoming,
                currentVideoIdProvider = { currentSponsorBlockVideoId() }
            )

            // Open system audio effects & LoudnessEnhancer on the incoming player's audioSessionId
            // while keeping the outgoing player's session alive until it finishes fading out!
            val isBitPerfect = (currentAudioPlaybackState.bitPerfectMode || currentAudioPlaybackState.usbExclusiveOutput) &&
                bitPerfectUsbController.status.value.connected
            val allowSystemFx = currentAudioPlaybackState.systemAudioEffects &&
                !audioOutputRouterManager.isSplitRoutingActive &&
                !isBitPerfect
            if (incoming.audioSessionId != C.AUDIO_SESSION_ID_UNSET && incoming.audioSessionId > 0) {
                audioFeatureManagers.toggleSystemAudioEffects(incoming.audioSessionId, allowSystemFx)
            }
            updateEightDReverb(
                enabled = com.myplayer.app.ui.myplayer.MyPlayerAudioFxDspBridge.eightDEnabled,
                reverbLevel = com.myplayer.app.ui.myplayer.MyPlayerAudioFxDspBridge.eightDReverbLevel
            )
            serviceScope.launch {
                val config = audioSettingsRepository.configFlow.firstOrNull()
                if (config != null) {
                    currentAudioConfig = config
                    updateLoudnessEnhancer(
                        enabled = config.loudnessNormalize && !audioOutputRouterManager.isSplitRoutingActive && !isBitPerfect,
                        gainMb = config.loudnessGainMb
                    )
                }
            }

            runCatching {
                mediaSession?.player = buildForwardingPlayer(incoming)
            }
        }

        override fun onOutgoingDeckReleased(outgoing: ExoPlayer) {
            runCatching { outgoing.removeListener(servicePlayerListener) }
            if (outgoing.audioSessionId != C.AUDIO_SESSION_ID_UNSET && outgoing.audioSessionId > 0) {
                audioFeatureManagers.toggleSystemAudioEffects(outgoing.audioSessionId, false)
            }
            fadingLoudnessEnhancer?.let { oldEnhancer ->
                runCatching { oldEnhancer.release() }
            }
            fadingLoudnessEnhancer = null
        }

        override fun requestNextTrackFromController() {
            playbackEventBus.emit(PlaybackEvent.SkipToNextRequested)
        }
    }

    private fun shouldCrossfadeIncomingSetMediaItems(targetDeck: ExoPlayer): Boolean {
        if (targetDeck !== this.player) return false
        // Only crossfade on automatic end-of-track transitions (never on manual song changes)
        return audioFeatureManagers.awaitingOnlineCrossfadeNext &&
            (targetDeck.isPlaying || targetDeck.playWhenReady || targetDeck.playbackState == Player.STATE_READY)
    }

    private fun buildForwardingPlayer(deckPlayer: ExoPlayer): Player {
        return object : androidx.media3.common.ForwardingPlayer(deckPlayer) {
            override fun getAvailableCommands(): Player.Commands {
                return super.getAvailableCommands().buildUpon()
                    .add(Player.COMMAND_SEEK_TO_NEXT)
                    .add(Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM)
                    .add(Player.COMMAND_SEEK_TO_PREVIOUS)
                    .add(Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM)
                    .build()
            }

            override fun isCommandAvailable(command: Int): Boolean {
                return if (command == Player.COMMAND_SEEK_TO_NEXT ||
                    command == Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM ||
                    command == Player.COMMAND_SEEK_TO_PREVIOUS ||
                    command == Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM
                ) {
                    true
                } else {
                    super.isCommandAvailable(command)
                }
            }

            override fun setMediaItems(mediaItems: MutableList<MediaItem>, startIndex: Int, startPositionMs: Long) {
                if (this@MusicService.player !== deckPlayer) {
                    this@MusicService.player.setMediaItems(mediaItems, startIndex, startPositionMs)
                    return
                }
                if (shouldCrossfadeIncomingSetMediaItems(deckPlayer)) {
                    audioFeatureManagers.interceptIncomingMediaItemsForCrossfade(
                        scope = serviceScope,
                        host = crossfadeHost,
                        outgoingPlayer = deckPlayer,
                        mediaItems = mediaItems,
                        startIndex = startIndex,
                        startPositionMs = startPositionMs
                    )
                    return
                }
                if (audioFeatureManagers.isCrossfading) {
                    audioFeatureManagers.abortActiveCrossfade(serviceScope)
                }
                super.setMediaItems(mediaItems, startIndex, startPositionMs)
            }

            override fun setMediaItems(mediaItems: MutableList<MediaItem>, resetPosition: Boolean) {
                if (this@MusicService.player !== deckPlayer) {
                    this@MusicService.player.setMediaItems(mediaItems, resetPosition)
                    return
                }
                if (shouldCrossfadeIncomingSetMediaItems(deckPlayer)) {
                    audioFeatureManagers.interceptIncomingMediaItemsForCrossfade(
                        scope = serviceScope,
                        host = crossfadeHost,
                        outgoingPlayer = deckPlayer,
                        mediaItems = mediaItems,
                        startIndex = 0,
                        startPositionMs = 0L
                    )
                    return
                }
                if (audioFeatureManagers.isCrossfading) {
                    audioFeatureManagers.abortActiveCrossfade(serviceScope)
                }
                super.setMediaItems(mediaItems, resetPosition)
            }

            override fun setMediaItem(mediaItem: MediaItem, startPositionMs: Long) {
                if (this@MusicService.player !== deckPlayer) {
                    this@MusicService.player.setMediaItem(mediaItem, startPositionMs)
                    return
                }
                if (shouldCrossfadeIncomingSetMediaItems(deckPlayer)) {
                    audioFeatureManagers.interceptIncomingMediaItemsForCrossfade(
                        scope = serviceScope,
                        host = crossfadeHost,
                        outgoingPlayer = deckPlayer,
                        mediaItems = listOf(mediaItem),
                        startIndex = 0,
                        startPositionMs = startPositionMs
                    )
                    return
                }
                if (audioFeatureManagers.isCrossfading) {
                    audioFeatureManagers.abortActiveCrossfade(serviceScope)
                }
                super.setMediaItem(mediaItem, startPositionMs)
            }

            override fun prepare() {
                if (android.os.SystemClock.elapsedRealtime() - audioFeatureManagers.lastInterceptedSetMediaItemsMs < 1_500L &&
                    audioFeatureManagers.isCrossfading
                ) {
                    return
                }
                if (this@MusicService.player !== deckPlayer) {
                    this@MusicService.player.prepare()
                    return
                }
                super.prepare()
            }

            override fun play() {
                zeroVolumeObserver?.onManualPlaybackAction()
                if (this@MusicService.player.playWhenReady &&
                    android.os.SystemClock.elapsedRealtime() - audioFeatureManagers.lastInterceptedSetMediaItemsMs < 1_500L &&
                    audioFeatureManagers.isCrossfading
                ) {
                    return
                }
                if (this@MusicService.player !== deckPlayer) {
                    this@MusicService.player.play()
                    return
                }
                super.play()
            }

            override fun pause() {
                zeroVolumeObserver?.onManualPlaybackAction()
                if (this@MusicService.player !== deckPlayer) {
                    this@MusicService.player.pause()
                    return
                }
                super.pause()
            }

            override fun seekToNext() {
                zeroVolumeObserver?.onManualPlaybackAction()
                val active = this@MusicService.player
                if (audioFeatureManagers.isCrossfading || audioFeatureManagers.awaitingOnlineCrossfadeNext) {
                    audioFeatureManagers.abortActiveCrossfade(serviceScope)
                }
                if (active.mediaItemCount > 1 && active.hasNextMediaItem()) {
                    active.seekToNext()
                } else {
                    playbackEventBus.emit(PlaybackEvent.SkipToNextRequested)
                }
            }

            override fun seekToNextMediaItem() {
                seekToNext()
            }

            override fun seekToPrevious() {
                zeroVolumeObserver?.onManualPlaybackAction()
                val active = this@MusicService.player
                if (audioFeatureManagers.isCrossfading || audioFeatureManagers.awaitingOnlineCrossfadeNext) {
                    audioFeatureManagers.abortActiveCrossfade(serviceScope)
                }
                if (active.mediaItemCount > 1 && active.hasPreviousMediaItem()) {
                    active.seekToPrevious()
                } else {
                    playbackEventBus.emit(PlaybackEvent.SkipToPreviousRequested)
                }
            }

            override fun seekToPreviousMediaItem() {
                seekToPrevious()
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        // Always build a fresh primary ExoPlayer deck for this service lifecycle so
        // restarting MusicService after onTaskRemoved/Doze never reuses a released singleton!
        player = deckFactory.createExoPlayerDeck(isPrimary = true)

        val powerManager = getSystemService(Context.POWER_SERVICE) as PowerManager
        wakeLock = powerManager.newWakeLock(
            PowerManager.PARTIAL_WAKE_LOCK,
            "MyPlayer:MusicServiceWakeLock"
        ).apply { setReferenceCounted(false) }

        val wifiManager = applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
        val wifiLockMode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            WifiManager.WIFI_MODE_FULL_LOW_LATENCY
        } else {
            @Suppress("DEPRECATION")
            WifiManager.WIFI_MODE_FULL_HIGH_PERF
        }
        wifiLock = wifiManager.createWifiLock(wifiLockMode, "MyPlayer:MusicServiceWifiLock").apply {
            setReferenceCounted(false)
        }

        val headsetTapHandler = android.os.Handler(android.os.Looper.getMainLooper())
        var headsetTapCount = 0
        var headsetTapRunnable: Runnable? = null
        var lastHandledDownTime = -1L
        val lastZeroDownEventMs = HashMap<Int, Long>()

        val callback = object : MediaLibrarySession.Callback {
            override fun onMediaButtonEvent(
                session: MediaSession,
                controllerInfo: MediaSession.ControllerInfo,
                intent: Intent
            ): Boolean {
                val keyEvent: android.view.KeyEvent? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableExtra(Intent.EXTRA_KEY_EVENT, android.view.KeyEvent::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    intent.getParcelableExtra(Intent.EXTRA_KEY_EVENT)
                }
                if (keyEvent != null) {
                    val isMultiTapKey = when (keyEvent.keyCode) {
                        android.view.KeyEvent.KEYCODE_HEADSETHOOK,
                        android.view.KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE -> true
                        else -> false
                    }
                    val isExplicitPlayKey = keyEvent.keyCode == android.view.KeyEvent.KEYCODE_MEDIA_PLAY
                    val isExplicitPauseKey = keyEvent.keyCode == android.view.KeyEvent.KEYCODE_MEDIA_PAUSE
                    val isSkipKey = keyEvent.keyCode == android.view.KeyEvent.KEYCODE_MEDIA_NEXT ||
                        keyEvent.keyCode == android.view.KeyEvent.KEYCODE_MEDIA_PREVIOUS

                    if (isMultiTapKey || isExplicitPlayKey || isExplicitPauseKey || isSkipKey) {
                        if (keyEvent.repeatCount > 0) return true
                        val action = keyEvent.action
                        val downTime = keyEvent.downTime
                        val keyCode = keyEvent.keyCode

                        // Dispatch on main looper for thread-safety; handle both standard ACTION_DOWN+UP
                        // and ACTION_UP-only Bluetooth AVRCP stacks while deduplicating synthetic downTime==0 pairs.
                        headsetTapHandler.post {
                            val nowMs = android.os.SystemClock.elapsedRealtime()
                            if (action == android.view.KeyEvent.ACTION_UP) {
                                // Skip if matching ACTION_DOWN was already handled; otherwise count UP-only tap
                                if (downTime > 0L && downTime == lastHandledDownTime) return@post
                                if (downTime == 0L) {
                                    val prevDownMs = lastZeroDownEventMs.remove(keyCode) ?: 0L
                                    if (prevDownMs > 0L && (nowMs - prevDownMs) < 500L) return@post
                                }
                            } else if (action == android.view.KeyEvent.ACTION_DOWN) {
                                lastHandledDownTime = downTime
                                if (downTime == 0L) {
                                    lastZeroDownEventMs[keyCode] = nowMs
                                }
                            } else {
                                return@post
                            }

                            val activePlayer = session.player
                            when {
                                isExplicitPlayKey -> {
                                    headsetTapRunnable?.let { headsetTapHandler.removeCallbacks(it) }
                                    headsetTapCount = 0
                                    if (!activePlayer.isPlaying) activePlayer.play()
                                }
                                isExplicitPauseKey -> {
                                    headsetTapRunnable?.let { headsetTapHandler.removeCallbacks(it) }
                                    headsetTapCount = 0
                                    if (activePlayer.isPlaying) activePlayer.pause()
                                }
                                isMultiTapKey -> {
                                    headsetTapCount++
                                    headsetTapRunnable?.let { headsetTapHandler.removeCallbacks(it) }
                                    val dispatch = Runnable {
                                        val taps = headsetTapCount
                                        headsetTapCount = 0
                                        when {
                                            taps == 1 -> {
                                                if (activePlayer.isPlaying) activePlayer.pause() else activePlayer.play()
                                            }
                                            taps == 2 -> {
                                                activePlayer.seekToNext()
                                            }
                                            taps >= 3 -> {
                                                activePlayer.seekToPrevious()
                                            }
                                        }
                                    }
                                    headsetTapRunnable = dispatch
                                    // 550ms window reliably captures Bluetooth AVRCP & wired double/triple taps
                                    headsetTapHandler.postDelayed(dispatch, 550L)
                                }
                                keyCode == android.view.KeyEvent.KEYCODE_MEDIA_NEXT -> {
                                    headsetTapRunnable?.let { headsetTapHandler.removeCallbacks(it) }
                                    headsetTapCount = 0
                                    activePlayer.seekToNext()
                                }
                                keyCode == android.view.KeyEvent.KEYCODE_MEDIA_PREVIOUS -> {
                                    headsetTapRunnable?.let { headsetTapHandler.removeCallbacks(it) }
                                    headsetTapCount = 0
                                    activePlayer.seekToPrevious()
                                }
                            }
                        }
                        return true
                    }
                }
                return super.onMediaButtonEvent(session, controllerInfo, intent)
            }
            override fun onConnect(
                session: MediaSession,
                controller: MediaSession.ControllerInfo
            ): MediaSession.ConnectionResult {
                val connectionResult = super.onConnect(session, controller)
                val sessionCommands = connectionResult.availableSessionCommands
                val playerCommands = connectionResult.availablePlayerCommands.buildUpon()
                    .add(Player.COMMAND_SEEK_TO_NEXT)
                    .add(Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM)
                    .add(Player.COMMAND_SEEK_TO_PREVIOUS)
                    .add(Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM)
                    .build()
                return MediaSession.ConnectionResult.accept(sessionCommands, playerCommands)
            }

            override fun onPlaybackResumption(
                mediaSession: MediaSession,
                controller: MediaSession.ControllerInfo
            ): ListenableFuture<MediaSession.MediaItemsWithStartPosition> {
                return Futures.immediateFuture(
                    MediaSession.MediaItemsWithStartPosition(
                        emptyList(),
                        C.INDEX_UNSET,
                        C.TIME_UNSET
                    )
                )
            }

            override fun onGetLibraryRoot(
                session: MediaLibrarySession,
                browser: MediaSession.ControllerInfo,
                params: LibraryParams?
            ): ListenableFuture<LibraryResult<MediaItem>> {
                val root = MediaItem.Builder()
                    .setMediaId("myplayer_root")
                    .setMediaMetadata(
                        MediaMetadata.Builder()
                            .setTitle("MyPlayer")
                            .setIsBrowsable(true)
                            .setIsPlayable(false)
                            .build()
                    )
                    .build()
                return Futures.immediateFuture(LibraryResult.ofItem(root, params))
            }

            override fun onGetChildren(
                session: MediaLibrarySession,
                browser: MediaSession.ControllerInfo,
                parentId: String,
                page: Int,
                pageSize: Int,
                params: LibraryParams?
            ): ListenableFuture<LibraryResult<ImmutableList<MediaItem>>> {
                return ioFuture {
                    val studio = com.myplayer.app.data.preferences.StudioRuntimeBridge.snapshot
                    val items: List<MediaItem> = when {
                        parentId == "myplayer_root" -> buildList {
                            val seenIds = mutableSetOf<String>()
                            studio.androidAutoSections.forEach { (key, enabled) ->
                                if (!enabled) return@forEach
                                val tab = when (key.lowercase()) {
                                    "foryou" -> browsableTab("tab_recent", "Recently Played")
                                    "liked" -> browsableTab("tab_liked", "Liked Songs")
                                    "songs" -> browsableTab("tab_library", "Local Library")
                                    "artists" -> browsableTab("artists", "Artists")
                                    "albums" -> browsableTab("albums", "Albums")
                                    "playlists" -> browsableTab("playlists", "Playlists")
                                    "downloaded" -> browsableTab("tab_downloaded", "Downloaded")
                                    else -> null
                                }
                                if (tab != null && seenIds.add(tab.mediaId)) add(tab)
                            }
                            if (seenIds.add("tab_downloaded")) {
                                add(browsableTab("tab_downloaded", "Downloaded"))
                            }
                            if (studio.androidAutoTargetPlaylist != "auto" && studio.androidAutoTargetPlaylist.isNotBlank()) {
                                add(browsableTab("tab_target_playlist", "Pinned Playlist"))
                            }
                            if (studio.androidAutoYoutubePlaylists) {
                                add(browsableTab("tab_yt_playlists", "YouTube Playlists"))
                            }
                            if (isEmpty()) {
                                add(browsableTab("tab_recent", "Recently Played"))
                                add(browsableTab("tab_downloaded", "Downloaded"))
                                add(browsableTab("tab_library", "Local Library"))
                            }
                        }
                        parentId == "tab_recent" -> {
                            val cutoff = System.currentTimeMillis() - 30L * 86_400_000L
                            playedSongHistoryDao.getPlayedHistory(cutoff).firstOrNull().orEmpty()
                                .take(50)
                                .map { h -> playableItem(h.id, h.title, h.artist, null) }
                        }
                        parentId == "tab_liked" -> {
                            favoriteDao.getFavoriteSongs().firstOrNull().orEmpty()
                                .take(50)
                                .map { song -> playableItem(song.id, song.title, song.artist, song.path) }
                        }
                        parentId == "tab_downloaded" -> {
                            downloadedSongDao.getAllDownloads().firstOrNull().orEmpty()
                                .take(50)
                                .map { d -> playableItem(d.id, d.title, d.artist, d.localPath) }
                        }
                        parentId == "tab_library" -> {
                            songDao.getAllSongs().firstOrNull().orEmpty()
                                .take(50)
                                .map { song -> playableItem(song.id, song.title, song.artist, song.path) }
                        }
                        parentId == "artists" -> {
                            songDao.getAllSongs().firstOrNull().orEmpty()
                                .map { it.artist.trim().ifBlank { "Unknown Artist" } }
                                .distinctBy { it.lowercase() }
                                .sortedBy { it.lowercase() }
                                .take(50)
                                .map { artistName -> browsableTab("artist_${android.net.Uri.encode(artistName)}", artistName) }
                        }
                        parentId.startsWith("artist_") -> {
                            val targetArtist = android.net.Uri.decode(parentId.removePrefix("artist_")).trim().lowercase()
                            songDao.getAllSongs().firstOrNull().orEmpty()
                                .filter { it.artist.trim().ifBlank { "Unknown Artist" }.lowercase() == targetArtist }
                                .take(50)
                                .map { song -> playableItem(song.id, song.title, song.artist, song.path) }
                        }
                        parentId == "albums" -> {
                            songDao.getAllSongs().firstOrNull().orEmpty()
                                .map { it.album.trim().ifBlank { "Unknown Album" } }
                                .distinctBy { it.lowercase() }
                                .sortedBy { it.lowercase() }
                                .take(50)
                                .map { albumName -> browsableTab("album_${android.net.Uri.encode(albumName)}", albumName) }
                        }
                        parentId.startsWith("album_") -> {
                            val targetAlbum = android.net.Uri.decode(parentId.removePrefix("album_")).trim().lowercase()
                            songDao.getAllSongs().firstOrNull().orEmpty()
                                .filter { it.album.trim().ifBlank { "Unknown Album" }.lowercase() == targetAlbum }
                                .take(50)
                                .map { song -> playableItem(song.id, song.title, song.artist, song.path) }
                        }
                        parentId == "playlists" -> {
                            playlistDao.get().getAllPlaylists().firstOrNull().orEmpty()
                                .take(50)
                                .map { p -> browsableTab("playlist_${p.id}", p.name) }
                        }
                        parentId == "tab_target_playlist" -> {
                            val target = studio.androidAutoTargetPlaylist.trim()
                            val pDao = playlistDao.get()
                            val songs = when {
                                target.equals("favorites", ignoreCase = true) -> {
                                    favoriteDao.getFavoriteSongs().firstOrNull().orEmpty()
                                }
                                target.isNotBlank() && !target.equals("auto", ignoreCase = true) -> {
                                    val allPlaylists = pDao.getAllPlaylists().firstOrNull().orEmpty()
                                    val targetId = target.toLongOrNull()
                                    val matched = allPlaylists.firstOrNull { p ->
                                        (targetId != null && p.id == targetId) ||
                                            p.name.equals(target, ignoreCase = true) ||
                                            p.externalId.equals(target, ignoreCase = true)
                                    }
                                    if (matched != null) {
                                        pDao.getSongsInPlaylist(matched.id).firstOrNull().orEmpty()
                                    } else {
                                        songDao.getAllSongs().firstOrNull().orEmpty()
                                    }
                                }
                                else -> songDao.getAllSongs().firstOrNull().orEmpty()
                            }
                            songs.take(50)
                                .map { song -> playableItem(song.id, song.title, song.artist, song.path) }
                        }
                        parentId == "tab_yt_playlists" -> {
                            val pDao = playlistDao.get()
                            val ytPlaylists = pDao.getPlaylistsBySourceSync(
                                com.myplayer.app.data.local.entity.PlaylistEntity.SOURCE_YOUTUBE
                            )
                            val playlists = ytPlaylists.ifEmpty {
                                pDao.getAllPlaylists().firstOrNull().orEmpty()
                            }
                            playlists.take(50)
                                .map { p -> browsableTab("playlist_${p.id}", p.name) }
                        }
                        parentId.startsWith("playlist_") -> {
                            val playlistId = parentId.removePrefix("playlist_").toLongOrNull()
                            if (playlistId != null) {
                                playlistDao.get().getSongsInPlaylist(playlistId).firstOrNull().orEmpty()
                                    .take(50)
                                    .map { song -> playableItem(song.id, song.title, song.artist, song.path) }
                            } else {
                                emptyList()
                            }
                        }
                        else -> emptyList()
                    }
                    LibraryResult.ofItemList(ImmutableList.copyOf(items), params)
                }
            }

            override fun onSearch(
                session: MediaLibrarySession,
                browser: MediaSession.ControllerInfo,
                query: String,
                params: LibraryParams?
            ): ListenableFuture<LibraryResult<Void>> {
                return ioFuture {
                    val q = query.trim().lowercase()
                    val count = songDao.getAllSongs().firstOrNull().orEmpty()
                        .count { it.title.lowercase().contains(q) || it.artist.lowercase().contains(q) }
                    session.notifySearchResultChanged(browser, query, count, params)
                    LibraryResult.ofVoid()
                }
            }

            override fun onGetSearchResult(
                session: MediaLibrarySession,
                browser: MediaSession.ControllerInfo,
                query: String,
                page: Int,
                pageSize: Int,
                params: LibraryParams?
            ): ListenableFuture<LibraryResult<ImmutableList<MediaItem>>> {
                return ioFuture {
                    val q = query.trim().lowercase()
                    val matches = songDao.getAllSongs().firstOrNull().orEmpty()
                        .filter { it.title.lowercase().contains(q) || it.artist.lowercase().contains(q) }
                        .take(30)
                        .map { song -> playableItem(song.id, song.title, song.artist, song.path) }
                    LibraryResult.ofItemList(ImmutableList.copyOf(matches), params)
                }
            }
        }

        // Enforce standard Android AudioFocus + BecomingNoisy on primary deck startup
        // unless Separate Sound / Simultaneous Playback or ignoreAudioFocus is active.
        val startupIgnoreFocus = com.myplayer.app.data.preferences.StudioRuntimeBridge.snapshot.ignoreAudioFocus
        val startupHandleFocus = audioOutputRouterManager.shouldHandleStandardAudioFocus && !startupIgnoreFocus
        lastAppliedIgnoreFocus = startupIgnoreFocus
        runCatching {
            player.setAudioAttributes(audioAttributes, /* handleAudioFocus = */ startupHandleFocus)
            player.setHandleAudioBecomingNoisy(startupHandleFocus)
        }

        // Clicking the media notification bar always redirects to MainActivity (Fix #6)
        val launchIntent = Intent(this, com.myplayer.app.MainActivity::class.java).apply {
            action = Intent.ACTION_MAIN
            addCategory(Intent.CATEGORY_LAUNCHER)
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val sessionActivityPendingIntent = android.app.PendingIntent.getActivity(
            this,
            0,
            launchIntent,
            android.app.PendingIntent.FLAG_UPDATE_CURRENT or android.app.PendingIntent.FLAG_IMMUTABLE
        )

        mediaSession = MediaLibrarySession.Builder(this, buildForwardingPlayer(player), callback)
            .setSessionActivity(sessionActivityPendingIntent)
            .build()

        sponsorBlockManager.attachToPlayer(
            scope = serviceScope,
            player = player,
            currentVideoIdProvider = { currentSponsorBlockVideoId() }
        )

        player.addListener(servicePlayerListener)
        musicHapticsController.bindToPlayer(player)

        // 1. MyPlayer Smooth Crossfade Engine (synced live with Audio FX Lab & AudioPlaybackStore)
        com.myplayer.app.ui.myplayer.MyPlayerAudioFxDspBridge.attachMasterDsp(masterAudioDspProcessor)
        com.myplayer.app.ui.myplayer.MyPlayerAudioFxDspBridge.loadFineTune(this)
        com.myplayer.app.ui.myplayer.MyPlayerAudioFxDspBridge.onFxActivityChanged = {
            applyBitPerfectAndFxPolicy(currentAudioPlaybackState, bitPerfectUsbController.status.value.connected)
        }
        serviceScope.launch {
            mixerStore.state.collect {
                applyBitPerfectAndFxPolicy(currentAudioPlaybackState, bitPerfectUsbController.status.value.connected)
            }
        }
        serviceScope.launch {
            var lastSplitRouting: Boolean? = null
            audioOutputRouterManager.state.collect {
                val nowSplit = audioOutputRouterManager.isSplitRoutingActive
                if (lastSplitRouting != nowSplit) {
                    lastSplitRouting = nowSplit
                    applyBitPerfectAndFxPolicy(
                        currentAudioPlaybackState,
                        bitPerfectUsbController.status.value.connected,
                        currentAudioConfig
                    )
                }
            }
        }
        com.myplayer.app.ui.myplayer.MyPlayerAudioFxDspBridge.onUpdateCrossfadeConfig = { enabled, seconds ->
            serviceScope.launch {
                runCatching { audioPlaybackStore.setCrossfade(enabled, seconds) }
            }
        }
        audioFeatureManagers.attachMyPlayerCrossfadeEngine(
            scope = serviceScope,
            host = crossfadeHost,
            isEnabled = {
                com.myplayer.app.data.preferences.StudioRuntimeBridge.snapshot.crossfadeGapless && (
                    currentAudioPlaybackState.crossfadeEnabled ||
                        com.myplayer.app.ui.myplayer.MyPlayerAudioFxDspBridge.isAnyCrossfadeActive
                    )
            },
            crossfadeDurationSec = currentAudioPlaybackState.crossfadeSeconds,
            crossfadeSecondsProvider = {
                if (com.myplayer.app.ui.myplayer.MyPlayerAudioFxDspBridge.isAnyCrossfadeActive) {
                    com.myplayer.app.ui.myplayer.MyPlayerAudioFxDspBridge.crossfadeSeconds
                } else {
                    currentAudioPlaybackState.crossfadeSeconds.toFloat()
                }
            }
        )

        // 1b. Keep USB DAC hardware volume bypass and Bit-Perfect FX policy synced on live USB hot-plug/unplug
        serviceScope.launch {
            bitPerfectUsbController.status.collect { dacStatus ->
                applyBitPerfectAndFxPolicy(currentAudioPlaybackState, dacStatus.connected)
            }
        }
        bitPerfectUsbController.onOutputConfigChanged = {
            serviceScope.launch(Dispatchers.Main.immediate) {
                if (::player.isInitialized &&
                    player.currentMediaItem != null &&
                    player.playbackState == Player.STATE_READY
                ) {
                    val index = player.currentMediaItemIndex
                    val pos = player.currentPosition.coerceAtLeast(0L)
                    val wasPlaying = player.playWhenReady
                    runCatching {
                        player.stop()
                        player.prepare()
                        if (index != C.INDEX_UNSET) player.seekTo(index, pos) else player.seekTo(pos)
                        player.playWhenReady = wasPlaying
                        if (wasPlaying) player.play()
                    }
                }
            }
        }

        // 2. Observe Master Audio & Playback Preferences (15-Band EQ, Studio Master Clarity, -14 LUFS, Bit-Perfect)
        serviceScope.launch {
            var prevStoreSpatial: Boolean? = null
            var prevStoreDolby: Boolean? = null
            audioPlaybackStore.stateFlow.collect { state ->
                currentAudioPlaybackState = state
                audioFeatureManagers.autoMixProEnabled = state.autoMixProEnabled
                bitPerfectUsbController.isCrossfadeConfigured =
                    state.crossfadeEnabled || state.autoMixProEnabled
                applyBitPerfectAndFxPolicy(state, bitPerfectUsbController.status.value.connected, currentAudioConfig)
                musicHapticsController.updateConfig(
                    com.myplayer.app.playback.haptics.MusicHapticsConfig(
                        enabled = state.musicHapticsEnabled,
                        mode = state.musicHapticsMode,
                        intensity = state.musicHapticsIntensity,
                    )
                )
                bitPerfectUsbController.setBitPerfectEnabled(
                    enabled = state.bitPerfectMode || state.usbExclusiveOutput,
                    usbExclusive = state.usbExclusiveOutput,
                    internalDirect = state.internalDirectOutput,
                    softwareVolumeUsb = state.softwareVolumeUsb,
                )
                bitPerfectUsbController.setPhoneOutputSampleRateHz(state.phoneHiResSampleRateHz)
                val isFirst = prevStoreSpatial == null && prevStoreDolby == null
                val spatialOrDolbyChanged = !isFirst &&
                    (state.spatialAudioEnabled != prevStoreSpatial || state.dolbySurroundAtmos != prevStoreDolby)
                prevStoreSpatial = state.spatialAudioEnabled
                prevStoreDolby = state.dolbySurroundAtmos
                if (spatialOrDolbyChanged || (isFirst && (state.spatialAudioEnabled || state.dolbySurroundAtmos))) {
                    com.myplayer.app.ui.myplayer.MyPlayerAudioFxDspBridge.spatialEnabled = state.spatialAudioEnabled
                    com.myplayer.app.ui.myplayer.MyPlayerAudioFxDspBridge.spatialIsSpeakersMode =
                        (state.spatialMode == com.myplayer.app.data.preferences.SpatialMode.SPEAKERS)
                    com.myplayer.app.ui.myplayer.MyPlayerAudioFxDspBridge.speakerAngleDeg = state.spatialSpeakerAngle
                    com.myplayer.app.ui.myplayer.MyPlayerAudioFxDspBridge.spatialAmount = state.spatialAmount
                    com.myplayer.app.ui.myplayer.MyPlayerAudioFxDspBridge.dolbySurroundEnabled = state.dolbySurroundAtmos
                    com.myplayer.app.ui.myplayer.MyPlayerAudioFxDspBridge.pushFx()
                }
            }
        }

        com.myplayer.app.ui.myplayer.MyPlayerAudioFxDspBridge.onUpdatePlaybackSpeedPitch = { speed, pitch ->
            serviceScope.launch(Dispatchers.Main.immediate) {
                try {
                    val params = androidx.media3.common.PlaybackParameters(
                        speed.coerceIn(0.1f, 8.0f),
                        pitch.coerceIn(0.1f, 8.0f)
                    )
                    desiredPlaybackParameters = params
                    val activeParams = if (isStrictDirectPath(currentAudioPlaybackState, bitPerfectUsbController.status.value.connected)) {
                        androidx.media3.common.PlaybackParameters.DEFAULT
                    } else {
                        params
                    }
                    player.playbackParameters = activeParams
                    audioFeatureManagers.fadingOutgoingPlayer?.playbackParameters = activeParams
                } catch (e: Exception) {
                    android.util.Log.w("MusicService", "Failed to set playbackParameters", e)
                }
            }
        }
        com.myplayer.app.ui.myplayer.MyPlayerAudioFxDspBridge.onUpdateEightDReverb = { en, lvl ->
            serviceScope.launch(Dispatchers.Main.immediate) {
                updateEightDReverb(en, lvl)
            }
        }

        // 3. Observe Legacy/Simple Audio Settings (Skip Silence, Clarity Presets, True-Dolby Spatial)
        serviceScope.launch {
            audioSettingsRepository.configFlow.collect { config ->
                currentAudioConfig = config
                lastWaveDspProcessor.updateDspConfig(
                    preset = config.clarityPreset,
                    dolby = config.trueDolbySpatial,
                    width = config.spatialWidth
                )
                applyBitPerfectAndFxPolicy(
                    currentAudioPlaybackState,
                    bitPerfectUsbController.status.value.connected,
                    config
                )
            }
        }

        // 4. Phase 1 Smart Playback Essentials: Zero-Volume Pause/Resume, Bluetooth Codec + Resume, Sleep Timer Schedules
        serviceScope.launch {
            settingsDataStore.zeroVolumeAutoPause.collect { zeroVolumeAutoPauseEnabled = it }
        }
        serviceScope.launch {
            settingsDataStore.resumeOnBluetoothConnect.collect { bluetoothAudioMonitor.resumeOnConnectEnabled = it }
        }
        serviceScope.launch {
            settingsDataStore.sleepTimerFadeSeconds.collect { sleepFadeSeconds = it }
        }
        serviceScope.launch {
            settingsDataStore.sleepTimerStopAfterSong.collect { sleepStopAfterSong = it }
        }
        serviceScope.launch {
            settingsDataStore.sleepTimerScheduleEnabled.collect { sleepScheduleEnabled = it }
        }
        serviceScope.launch {
            settingsDataStore.sleepTimerScheduleMode.collect { sleepScheduleMode = it }
        }
        serviceScope.launch {
            settingsDataStore.sleepTimerScheduleTime.collect { sleepScheduleTime = it }
        }
        serviceScope.launch {
            settingsDataStore.sleepTimerScheduleMinutes.collect { sleepScheduleMinutes = it }
        }
        val studioPrefs = applicationContext.getSharedPreferences("studio_runtime_prefs", Context.MODE_PRIVATE)
        studioPrefsListener = android.content.SharedPreferences.OnSharedPreferenceChangeListener { _, _ ->
            serviceScope.launch(Dispatchers.Main.immediate) {
                applyBitPerfectAndFxPolicy(
                    currentAudioPlaybackState,
                    bitPerfectUsbController.status.value.connected,
                    currentAudioConfig
                )
                audioOutputRouterManager.refreshConnectedDevicesAndApplyRouting(
                    forceReapply = false,
                    attemptSystemTransfer = false
                )
            }
        }.also { studioPrefs.registerOnSharedPreferenceChangeListener(it) }

        zeroVolumeObserver = ZeroVolumePlaybackObserver(
            context = applicationContext,
            isEnabled = {
                zeroVolumeAutoPauseEnabled ||
                    com.myplayer.app.data.preferences.StudioRuntimeBridge.snapshot.pauseOnMute
            },
            isPlaying = { ::player.isInitialized && player.isPlaying },
            isCasting = { localCastManager.activeDevice.value != null },
            onAutoPause = {
                if (::player.isInitialized && player.isPlaying) {
                    player.pause()
                }
            },
            onAutoResume = {
                if (::player.isInitialized && !player.isPlaying && player.mediaItemCount > 0) {
                    if (player.playbackState == Player.STATE_IDLE) player.prepare()
                    player.play()
                }
            }
        ).also { it.start() }

        bluetoothAudioMonitor.onBluetoothConnectedForResume = {
            if (::player.isInitialized &&
                player.playbackState == Player.STATE_READY &&
                player.mediaItemCount > 0 &&
                !player.isPlaying
            ) {
                player.play()
            }
        }
        bluetoothAudioMonitor.start()

        serviceScope.launch {
            kotlinx.coroutines.flow.combine(
                playbackStateManager.currentSong,
                playbackStateManager.currentOnlineSong,
                playbackStateManager.isPlaying
            ) { local, online, playing ->
                Triple(local, online, playing)
            }.collect { (local, online, playing) ->
                val title = local?.title ?: online?.title
                val artist = local?.artist ?: online?.artist
                val art = local?.albumArt ?: online?.thumbnailUrl
                val durationMs = local?.duration?.takeIf { it > 0L }
                    ?: online?.durationMs?.takeIf { it > 0L }
                    ?: runCatching { player.duration.takeIf { it > 0L } }.getOrNull()
                    ?: 0L
                val positionMs = runCatching { player.currentPosition.coerceAtLeast(0L) }.getOrDefault(0L)
                com.myplayer.app.widget.MyPlayerWidgetSnapshot.update(
                    context = applicationContext,
                    title = title,
                    artist = artist,
                    artUri = art,
                    isPlaying = playing,
                    positionMs = positionMs,
                    durationMs = durationMs,
                    shuffleEnabled = runCatching { player.shuffleModeEnabled }.getOrDefault(false),
                    repeatMode = runCatching { player.repeatMode }.getOrDefault(Player.REPEAT_MODE_OFF)
                )
            }
        }
    }

    private fun syncWidgetAndTileSnapshot(playing: Boolean) {
        val local = playbackStateManager.currentSong.value
        val online = playbackStateManager.currentOnlineSong.value
        val durationMs = local?.duration?.takeIf { it > 0L }
            ?: online?.durationMs?.takeIf { it > 0L }
            ?: runCatching { player.duration.takeIf { it > 0L } }.getOrNull()
            ?: 0L
        val positionMs = runCatching { player.currentPosition.coerceAtLeast(0L) }.getOrDefault(0L)
        com.myplayer.app.widget.MyPlayerWidgetSnapshot.update(
            context = applicationContext,
            title = local?.title ?: online?.title,
            artist = local?.artist ?: online?.artist,
            artUri = local?.albumArt ?: online?.thumbnailUrl,
            isPlaying = playing,
            positionMs = positionMs,
            durationMs = durationMs,
            shuffleEnabled = runCatching { player.shuffleModeEnabled }.getOrDefault(false),
            repeatMode = runCatching { player.repeatMode }.getOrDefault(Player.REPEAT_MODE_OFF)
        )
    }

    private fun isSpeakerOutputActive(): Boolean {
        val am = runCatching { getSystemService(Context.AUDIO_SERVICE) as? android.media.AudioManager }.getOrNull()
            ?: return false
        return runCatching {
            val outs = am.getDevices(android.media.AudioManager.GET_DEVICES_OUTPUTS)
            val hasHeadphones = outs.any {
                it.type == android.media.AudioDeviceInfo.TYPE_WIRED_HEADSET ||
                    it.type == android.media.AudioDeviceInfo.TYPE_WIRED_HEADPHONES ||
                    it.type == android.media.AudioDeviceInfo.TYPE_USB_HEADSET
            }
            val hasBtOrExtSpeaker = outs.any {
                it.type == android.media.AudioDeviceInfo.TYPE_BLUETOOTH_A2DP ||
                    it.type == android.media.AudioDeviceInfo.TYPE_LINE_ANALOG ||
                    it.type == android.media.AudioDeviceInfo.TYPE_LINE_DIGITAL ||
                    it.type == android.media.AudioDeviceInfo.TYPE_AUX_LINE ||
                    (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && it.type == 27 /* TYPE_BLE_SPEAKER */)
            }
            hasBtOrExtSpeaker || !hasHeadphones
        }.getOrDefault(false)
    }

    private fun updateLoudnessEnhancer(enabled: Boolean, gainMb: Int) {
        val shouldAttach = enabled && gainMb > 0
        if (!shouldAttach) {
            // Release any idle LoudnessEnhancer instead of keeping an unused native AudioEffect
            // attached to the AudioTrack session (which silently mutes audio on some OEM devices after Doze).
            runCatching {
                loudnessEnhancer?.enabled = false
                loudnessEnhancer?.release()
            }
            loudnessEnhancer = null
            loudnessSessionId = C.AUDIO_SESSION_ID_UNSET
            return
        }
        val sessionId = player.audioSessionId
        if (sessionId != C.AUDIO_SESSION_ID_UNSET && sessionId != 0) {
            try {
                if (loudnessEnhancer != null && loudnessSessionId != sessionId) {
                    // Preserve outgoing player's LoudnessEnhancer during crossfade until it is released!
                    if (fadingLoudnessEnhancer == null) {
                        fadingLoudnessEnhancer = loudnessEnhancer
                    } else {
                        runCatching { loudnessEnhancer?.release() }
                    }
                    loudnessEnhancer = null
                }
                if (loudnessEnhancer == null) {
                    loudnessEnhancer = android.media.audiofx.LoudnessEnhancer(sessionId)
                    loudnessSessionId = sessionId
                }
                val safeGainMb = if (isSpeakerOutputActive()) gainMb.coerceAtMost(450) else gainMb.coerceAtMost(900)
                loudnessEnhancer?.setTargetGain(safeGainMb)
                loudnessEnhancer?.enabled = true
            } catch (e: Exception) {
                android.util.Log.w("MusicService", "Failed to update LoudnessEnhancer", e)
            }
        }
    }

    private fun updateEightDReverb(enabled: Boolean, reverbLevel: Float) {
        // Rendered directly in PCM by Multiband8d16dAudioProcessor for universal USB DAC + headphone support
        releaseEightDReverb()
    }

    private fun releaseEightDReverb() {
        runCatching {
            eightDReverb?.enabled = false
            eightDReverb?.release()
        }
        eightDReverb = null
        eightDReverbSessionId = C.AUDIO_SESSION_ID_UNSET
    }

    private fun isTransitionOrRecoveryState(state: PlaybackMachineState): Boolean {
        return state == PlaybackMachineState.RESOLVING ||
            state == PlaybackMachineState.PREPARING ||
            state == PlaybackMachineState.BUFFERING ||
            state == PlaybackMachineState.RECOVERING
    }

    private fun acquireLocks() {
        delayedLockReleaseJob?.cancel()
        delayedLockReleaseJob = null
        if (wakeLock?.isHeld == false) {
            wakeLock?.acquire(4 * 60 * 60 * 1000L)
        }
        if (wifiLock?.isHeld == false) {
            wifiLock?.acquire()
        }
    }

    private fun updateServiceLocks(keepActive: Boolean) {
        if (keepActive || isTransitionOrRecoveryState(playbackStateManager.playbackMachineState.value)) {
            acquireLocks()
        } else {
            // Grace period (15s) before releasing CPU/Wi-Fi locks on pause/track-switch so
            // Android Doze never kills an online stream resolution or brief pause while screen is off.
            delayedLockReleaseJob?.cancel()
            delayedLockReleaseJob = serviceScope.launch {
                kotlinx.coroutines.delay(15_000L)
                val stillIdle = !player.isPlaying &&
                    !player.playWhenReady &&
                    !isTransitionOrRecoveryState(playbackStateManager.playbackMachineState.value)
                if (stillIdle) {
                    releaseLocks()
                }
            }
        }
    }

    private fun releaseLocks() {
        delayedLockReleaseJob?.cancel()
        delayedLockReleaseJob = null
        if (wakeLock?.isHeld == true) wakeLock?.release()
        if (wifiLock?.isHeld == true) wifiLock?.release()
    }

    private fun currentSponsorBlockVideoId(): String? {
        val song = playbackStateManager.currentSong.value
        return playbackStateManager.currentOnlineSong.value?.videoId?.takeIf { it.isNotBlank() }
            ?: song?.videoId?.takeIf { it.isNotBlank() }
            ?: song?.path?.takeIf { it.startsWith("online://") }?.removePrefix("online://")?.takeIf { it.isNotBlank() }
            ?: song?.id?.takeIf { it.startsWith("online://") }?.removePrefix("online://")?.takeIf { it.isNotBlank() }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        // Android 12+ throws ForegroundServiceDidNotStartInTimeException if the system starts
        // MusicService via startForegroundService() (e.g. cold-start MEDIA_BUTTON or resumption)
        // and Media3 never promotes it because the player has no active items yet.
        val startedForForegroundOrMedia = intent != null && (
            intent.action == Intent.ACTION_MEDIA_BUTTON ||
                !::player.isInitialized ||
                (!player.isPlaying && !player.playWhenReady)
            )
        if (startedForForegroundOrMedia) {
            ensureBootstrapForegroundNotification()
        }

        val result = super.onStartCommand(intent, flags, startId)

        if (startedForForegroundOrMedia) {
            bootstrapCleanupJob?.cancel()
            bootstrapCleanupJob = serviceScope.launch {
                delay(1500L)
                val idleAndEmpty = ::player.isInitialized &&
                    !player.playWhenReady &&
                    !player.isPlaying &&
                    player.mediaItemCount == 0 &&
                    !isTransitionOrRecoveryState(playbackStateManager.playbackMachineState.value)
                if (idleAndEmpty) {
                    runCatching {
                        ServiceCompat.stopForeground(this@MusicService, ServiceCompat.STOP_FOREGROUND_REMOVE)
                    }
                    stopSelf(startId)
                }
            }
        }
        return result
    }

    private fun <T> ioFuture(block: suspend () -> T): ListenableFuture<T> {
        val future = SettableFuture.create<T>()
        serviceScope.launch(Dispatchers.IO) {
            try {
                future.set(block())
            } catch (t: Throwable) {
                future.setException(t)
            }
        }
        return future
    }

    private fun browsableTab(id: String, title: String): MediaItem = MediaItem.Builder()
        .setMediaId(id)
        .setMediaMetadata(
            MediaMetadata.Builder()
                .setTitle(title)
                .setIsBrowsable(true)
                .setIsPlayable(false)
                .build()
        )
        .build()

    private fun playableItem(id: String, title: String, artist: String, uriPath: String?): MediaItem {
        val builder = MediaItem.Builder()
            .setMediaId(id)
            .setMediaMetadata(
                MediaMetadata.Builder()
                    .setTitle(title)
                    .setArtist(artist)
                    .setIsBrowsable(false)
                    .setIsPlayable(true)
                    .build()
            )
        if (!uriPath.isNullOrBlank()) {
            builder.setUri(uriPath)
        }
        return builder.build()
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaLibrarySession? {
        return mediaSession
    }

    @androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
    override fun onUpdateNotification(
        session: MediaSession,
        startInForegroundRequired: Boolean
    ) {
        val state = playbackStateManager.playbackMachineState.value
        val isResolvingOrRecovering = isTransitionOrRecoveryState(state)
        val keepForeground = startInForegroundRequired ||
            player.playWhenReady ||
            isResolvingOrRecovering ||
            player.playbackState == Player.STATE_BUFFERING
        if (keepForeground) {
            bootstrapCleanupJob?.cancel()
            acquireLocks()
        }
        try {
            super.onUpdateNotification(session, keepForeground)
        } catch (e: Exception) {
            android.util.Log.w("MusicService", "onUpdateNotification failed (keepForeground=$keepForeground): ${e.message}")
            if (keepForeground) {
                ensureBootstrapForegroundNotification()
            }
        }
    }

    override fun onDestroy() {
        com.myplayer.app.ui.myplayer.MyPlayerAudioFxDspBridge.onUpdatePlaybackSpeedPitch = null
        com.myplayer.app.ui.myplayer.MyPlayerAudioFxDspBridge.onUpdateCrossfadeConfig = null
        com.myplayer.app.ui.myplayer.MyPlayerAudioFxDspBridge.onUpdateEightDReverb = null
        bitPerfectUsbController.onOutputConfigChanged = null
        bitPerfectUsbController.onServiceDestroyed()
        zeroVolumeObserver?.stop()
        zeroVolumeObserver = null
        studioPrefsListener?.let { listener ->
            runCatching {
                applicationContext.getSharedPreferences("studio_runtime_prefs", Context.MODE_PRIVATE)
                    .unregisterOnSharedPreferenceChangeListener(listener)
            }
        }
        studioPrefsListener = null
        bluetoothAudioMonitor.stop()
        audioFx.sleepTimerGainMultiplier = 1.0f
        releaseEightDReverb()
        releaseLocks()
        try {
            fadingLoudnessEnhancer?.release()
            fadingLoudnessEnhancer = null
            loudnessEnhancer?.release()
            loudnessEnhancer = null
        } catch (_: Exception) {}
        try {
            audioFeatureManagers.release()
        } catch (_: Exception) {}
        runCatching { musicHapticsController.release() }
        transientFocusRecoveryJob?.cancel()
        transientFocusRecoveryJob = null
        bootstrapCleanupJob?.cancel()
        serviceScope.cancel()
        mediaSession?.run {
            release()
            mediaSession = null
        }
        if (::player.isInitialized) {
            runCatching { player.removeListener(servicePlayerListener) }
            deckFactory.releaseExoPlayerDeck(player)
        }
        super.onDestroy()
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        super.onTaskRemoved(rootIntent)
        val stopOnClear = com.myplayer.app.data.preferences.StudioRuntimeBridge.snapshot.stopMusicOnTaskClear
        if (stopOnClear || !player.playWhenReady || player.playbackState == Player.STATE_ENDED) {
            if (stopOnClear && ::player.isInitialized) {
                runCatching {
                    player.playWhenReady = false
                    player.pause()
                    player.stop()
                }
            }
            releaseLocks()
            stopSelf()
        }
    }
}