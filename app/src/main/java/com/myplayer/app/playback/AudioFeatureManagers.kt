package com.myplayer.app.playback

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.media.audiofx.AudioEffect
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.provider.Settings
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.exoplayer.ExoPlayer
import com.myplayer.app.data.local.dao.CachedLyricsDao
import com.myplayer.app.data.local.dao.PlaylistTransitionDao
import com.myplayer.app.di.MyPlayerDeckFactory
import com.myplayer.app.mixit.MixItPlanner
import com.myplayer.app.playback.automix.AutoMixCamelotClassifier
import com.myplayer.app.playback.automix.AutoMixPhase
import com.myplayer.app.playback.automix.AutoMixTelemetry
import com.myplayer.app.playback.automix.CamelotKey
import com.myplayer.app.playback.automix.CrossmixAnalysisRepository
import com.myplayer.app.playback.automix.CrossmixPlan
import com.myplayer.app.playback.automix.CrossmixPlanner
import com.myplayer.app.playback.automix.CrossmixRole
import com.myplayer.app.playback.automix.CrossmixSettings
import com.myplayer.app.playback.automix.CrossmixTrackInput
import com.myplayer.app.playback.automix.TrackAnalysis
import com.myplayer.app.playback.dsp.MyPlayerCrossmixAudioProcessor
import com.myplayer.app.playback.dsp.MyPlayerCrossmixRole
import com.myplayer.app.playback.dsp.MyPlayerCrossmixStyle
import com.myplayer.app.ui.myplayer.MyPlayerAudioFxDspBridge
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.net.URLEncoder
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject

internal fun didOutgoingReachEndDuringUnpromotedCrossfade(
    playbackState: Int,
    durationMs: Long,
    positionMs: Long
): Boolean = playbackState == Player.STATE_ENDED ||
    (durationMs > 0L && positionMs >= (durationMs - 350L).coerceAtLeast(0L))

/**
 * Host callbacks implemented by [MusicService] so [AudioFeatureManagers] can promote a newly
 * prepared incoming [ExoPlayer] deck without ever seeking or interrupting the outgoing deck
 * (ported from MyPlayer's `CrossmixDirector.Host` & `performCrossfadeSwap`).
 */
interface MyPlayerCrossfadeHost {
    val activePlayer: ExoPlayer
    fun promoteIncomingDeck(incoming: ExoPlayer, outgoing: ExoPlayer)
    fun onOutgoingDeckReleased(outgoing: ExoPlayer)
    fun requestNextTrackFromController()
}

@OptIn(UnstableApi::class)
@Singleton
class AudioFeatureManagers @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val okHttpClient: OkHttpClient,
    private val deckFactory: MyPlayerDeckFactory,
    private val analysisRepository: CrossmixAnalysisRepository,
    private val playlistTransitionDao: PlaylistTransitionDao,
    private val cachedLyricsDao: CachedLyricsDao,
) {
    private var crossfadeMonitorJob: Job? = null
    private var activeRampJob: Job? = null
    private var onlineInterceptTimeoutJob: Job? = null
    private var preparePlanJob: Job? = null
    private var telemetryClearJob: Job? = null

    private val _automixTelemetry = MutableStateFlow(AutoMixTelemetry())
    val automixTelemetry: StateFlow<AutoMixTelemetry> = _automixTelemetry.asStateFlow()

    @Volatile var activePlaylistId: Long? = null
        private set
    @Volatile var activePlaylistMixItEnabled: Boolean = false
        private set
    @Volatile var autoMixProEnabled: Boolean = true

    fun setPlaylistMixContext(playlistId: Long?, mixItEnabled: Boolean) {
        activePlaylistId = playlistId
        activePlaylistMixItEnabled = mixItEnabled
    }

    private data class PreparedTransition(
        val key: String,
        val plan: CrossmixPlan,
        val outAnalysis: TrackAnalysis?,
        val inAnalysis: TrackAnalysis?,
        val keyPairLabel: String?,
        val harmonicTier: com.myplayer.app.playback.automix.HarmonicCompatibilityTier?,
        val isCustomMixIt: Boolean,
    )

    @Volatile private var preparedTransition: PreparedTransition? = null
    @Volatile private var preparingKey: String? = null

    @Volatile var fadingOutgoingPlayer: ExoPlayer? = null
        private set

    @Volatile var isCrossfading: Boolean = false
        private set

    @Volatile var awaitingOnlineCrossfadeNext: Boolean = false
        private set

    @Volatile var lastInterceptedSetMediaItemsMs: Long = 0L
        private set

    val shouldKeepOutgoingPlayingOnResolve: Boolean
        get() = awaitingOnlineCrossfadeNext || isCrossfading

    private var pendingIncomingPlayer: ExoPlayer? = null

    @Volatile private var pendingFadeDurationMs: Long = 5_000L
    @Volatile private var handledOutgoingKey: String? = null
    @Volatile private var transitionEpoch: Long = 0L

    private var attachedHost: MyPlayerCrossfadeHost? = null
    private var attachedPlayer: ExoPlayer? = null
    private var transitionListener: Player.Listener? = null

    companion object {
        private const val CROSSFADE_FRAME_MS = 16L
        private const val INCOMING_START_WAIT_MS = 10_000L

        /**
         * Constant-power equal-loudness gains `(outgoingGain, incomingGain)` for normalized
         * crossfade [progress] in `0f..1f`. `out^2 + in^2 == 1.0` so combined volume never dips.
         */
        internal fun equalPowerGains(progress: Float): Pair<Float, Float> {
            val p = progress.coerceIn(0f, 1f)
            val angle = p * (PI / 2.0)
            return cos(angle).toFloat().coerceIn(0f, 1f) to sin(angle).toFloat().coerceIn(0f, 1f)
        }

        /**
         * Equal-power gains with gentle midpoint headroom (-1.3 dB at p=0.5) so two loudness-mastered
         * tracks summed in Android's 16-bit integer AudioFlinger mixer never clip/distort.
         */
        internal fun antiClipMixGains(progress: Float): Pair<Float, Float> {
            val p = progress.coerceIn(0f, 1f)
            val (outGain, inGain) = equalPowerGains(p)
            val headroom = (1.0 - 0.14 * sin(PI * p)).toFloat().coerceIn(0.82f, 1.0f)
            return (outGain * headroom).coerceIn(0f, 1f) to (inGain * headroom).coerceIn(0f, 1f)
        }
    }

    /**
     * 1. SYSTEM AUDIO EFFECTS (Let Dolby / equalizer apps process MyPlayer audio)
     */
    fun toggleSystemAudioEffects(audioSessionId: Int, enable: Boolean) {
        if (audioSessionId <= 0) return
        val action = if (enable) {
            AudioEffect.ACTION_OPEN_AUDIO_EFFECT_CONTROL_SESSION
        } else {
            AudioEffect.ACTION_CLOSE_AUDIO_EFFECT_CONTROL_SESSION
        }
        val intent = Intent(action).apply {
            putExtra(AudioEffect.EXTRA_AUDIO_SESSION, audioSessionId)
            putExtra(AudioEffect.EXTRA_PACKAGE_NAME, context.packageName)
            putExtra(AudioEffect.EXTRA_CONTENT_TYPE, AudioEffect.CONTENT_TYPE_MUSIC)
        }
        context.sendBroadcast(intent)
    }

    /**
     * 2. MYPLAYER TRUE DUAL-DECK FULL-DSP CROSSFADE ENGINE
     *
     * Fixes both issues from the previous implementation:
     * - Fix 1 (Zero Millisecond Dropout): Outgoing Track A NEVER leaves the [ExoPlayer] it started on!
     *   It is never sought (`currentPosition + 80ms`), never handed off to a tail player, and never
     *   muted until Incoming Track B is `STATE_READY`, `isPlaying`, and actively advancing audio frames.
     * - Fix 2 (Zero Audio Quality Change): Incoming Track B is loaded at `0:00` onto a new [ExoPlayer]
     *   created via [MyPlayerDeckFactory.createExoPlayerDeck], which carries the EXACT SAME full DSP
     *   pipeline ([MasterAudioDspProcessor], [LastWaveDspAudioProcessor], Spatial, Reverb, Loudness,
     *   [MyPlayerCrossmixAudioProcessor], [MyPlayerVolumeSink], and [AudioOutputRouterManager] routing).
     */
    fun attachMyPlayerCrossfadeEngine(
        scope: CoroutineScope,
        host: MyPlayerCrossfadeHost,
        isEnabled: () -> Boolean,
        crossfadeDurationSec: Int = 5,
        crossfadeSecondsProvider: () -> Float = {
            if (MyPlayerAudioFxDspBridge.crossfadeEnabled) MyPlayerAudioFxDspBridge.crossfadeSeconds
            else crossfadeDurationSec.toFloat()
        }
    ) {
        crossfadeMonitorJob?.cancel()
        abortActiveCrossfade(scope)
        attachedHost = host
        rebindListenerToActivePlayer(host.activePlayer, crossfadeSecondsProvider)

        fun isCrossfadeActive(): Boolean {
            if (BitPerfectUsbController.isDirectUsbRoutingActive ||
                BitPerfectUsbController.liveStatus.value.bitPerfectActive
            ) {
                return false
            }
            val player = host.activePlayer
            return (isEnabled() || MyPlayerAudioFxDspBridge.crossfadeEnabled) &&
                player.repeatMode != Player.REPEAT_MODE_ONE
        }

        fun resolveFadeWindowMs(trackDurationMs: Long = C.TIME_UNSET): Long {
            val fadeSec = crossfadeSecondsProvider().coerceIn(1f, 12f)
            val requestedMs = (fadeSec * 1000f).toLong().coerceIn(1500L, 12_000L)
            return if (trackDurationMs > 12_000L) {
                requestedMs.coerceAtMost((trackDurationMs / 3L).coerceAtLeast(1500L))
            } else {
                requestedMs
            }
        }

        crossfadeMonitorJob = scope.launch(Dispatchers.Main) {
            while (isActive) {
                delay(40L)
                val player = host.activePlayer

                if (!isCrossfadeActive()) {
                    if (isCrossfading || awaitingOnlineCrossfadeNext) {
                        abortActiveCrossfade(scope)
                    }
                    if (player.volume < 1.0f) {
                        player.volume = 1.0f
                    }
                    handledOutgoingKey = null
                    continue
                }

                if (isCrossfading || awaitingOnlineCrossfadeNext) {
                    continue
                }

                if (player.volume < 0.999f) {
                    player.volume = 1.0f
                }

                if (!player.isPlaying || player.playbackState != Player.STATE_READY) {
                    continue
                }

                val duration = player.duration
                val position = player.currentPosition
                val currentItem = player.currentMediaItem ?: continue
                val currentMediaId = currentItem.mediaId
                val outgoingKey = "$transitionEpoch:$currentMediaId"

                val remainingMs = if (duration > 0L) duration - position else Long.MAX_VALUE
                if ((autoMixProEnabled || activePlaylistMixItEnabled) &&
                    duration > 14_000L &&
                    position > 1_500L &&
                    remainingMs in 1_500L..42_000L &&
                    preparedTransition?.key != outgoingKey &&
                    preparingKey != outgoingKey &&
                    outgoingKey != handledOutgoingKey &&
                    player.mediaItemCount > 1 &&
                    player.hasNextMediaItem()
                ) {
                    val nextIndex = player.nextMediaItemIndex
                    if (nextIndex != C.INDEX_UNSET) {
                        val nextItem = player.getMediaItemAt(nextIndex)
                        prepareAutoMixOrMixItAsync(
                            scope = scope,
                            outgoingKey = outgoingKey,
                            outgoingItem = currentItem,
                            outgoingDurationMs = duration,
                            incomingItem = nextItem,
                        )
                    }
                }

                if (duration > 14_000L && position > 2_000L && outgoingKey != handledOutgoingKey) {
                    val prepared = preparedTransition?.takeIf { it.key == outgoingKey }
                    val fadeWindowMs = prepared?.let {
                        (it.plan.effectiveLengthBeats * it.plan.outBeatMs).toLong().coerceIn(1_500L, 28_000L)
                    } ?: resolveFadeWindowMs(duration)

                    val prewarmLeadMs = if (player.mediaItemCount > 1 && player.hasNextMediaItem()) 600L else 1_200L
                    val shouldTrigger = if (prepared != null) {
                        val targetStart = prepared.plan.outStartMs.coerceIn(2_000L, (duration - 800L).coerceAtLeast(2_000L))
                        position in (targetStart - prewarmLeadMs)..(duration - 400L)
                    } else {
                        remainingMs in 500L..(fadeWindowMs + prewarmLeadMs)
                    }

                    if (shouldTrigger) {
                        // Optional gapless album check (skip only when not a custom MixIt playlist pair)
                        if (prepared?.isCustomMixIt != true &&
                            MyPlayerAudioFxDspBridge.keepGaplessAlbums &&
                            isNextItemSameGaplessAlbum(player)
                        ) {
                            handledOutgoingKey = outgoingKey
                            continue
                        }

                        handledOutgoingKey = outgoingKey
                        pendingFadeDurationMs = fadeWindowMs

                        if (player.mediaItemCount > 1 && player.hasNextMediaItem()) {
                            val nextIndex = player.nextMediaItemIndex
                            if (nextIndex != C.INDEX_UNSET) {
                                startMultiItemDeckCrossfade(
                                    scope = scope,
                                    host = host,
                                    outgoingPlayer = player,
                                    targetNextIndex = nextIndex,
                                    fadeDurationMs = fadeWindowMs,
                                    prepared = prepared,
                                )
                            }
                        } else {
                            awaitingOnlineCrossfadeNext = true
                            onlineInterceptTimeoutJob?.cancel()
                            onlineInterceptTimeoutJob = scope.launch(Dispatchers.Main) {
                                delay(8_000L)
                                awaitingOnlineCrossfadeNext = false
                                if (host.activePlayer.playbackState == Player.STATE_ENDED) {
                                    host.requestNextTrackFromController()
                                }
                            }
                            host.requestNextTrackFromController()
                        }
                    }
                }
            }
        }
    }

    /**
     * Legacy overload preserved for binary/source compatibility if called directly.
     */
    fun attachCrossfadeMonitor(
        scope: CoroutineScope,
        exoPlayer: ExoPlayer,
        isEnabled: () -> Boolean,
        crossfadeDurationSec: Int = 5,
        crossfadeSecondsProvider: () -> Float = {
            if (MyPlayerAudioFxDspBridge.crossfadeEnabled) MyPlayerAudioFxDspBridge.crossfadeSeconds
            else crossfadeDurationSec.toFloat()
        },
        dataSourceFactory: DataSource.Factory? = null,
        onTriggerNextTrack: (() -> Unit)? = null
    ) {
        val fallbackHost = object : MyPlayerCrossfadeHost {
            override val activePlayer: ExoPlayer get() = attachedPlayer ?: exoPlayer
            override fun promoteIncomingDeck(incoming: ExoPlayer, outgoing: ExoPlayer) {
                attachedPlayer = incoming
            }
            override fun onOutgoingDeckReleased(outgoing: ExoPlayer) {}
            override fun requestNextTrackFromController() {
                onTriggerNextTrack?.invoke()
            }
        }
        attachMyPlayerCrossfadeEngine(
            scope = scope,
            host = fallbackHost,
            isEnabled = isEnabled,
            crossfadeDurationSec = crossfadeDurationSec,
            crossfadeSecondsProvider = crossfadeSecondsProvider
        )
    }

    private fun isNextItemSameGaplessAlbum(player: ExoPlayer): Boolean {
        if (player.mediaItemCount <= 1) return false
        val nextIndex = player.nextMediaItemIndex
        if (nextIndex == C.INDEX_UNSET) return false
        val currentAlbum = player.currentMediaItem?.mediaMetadata?.albumTitle?.toString()?.trim()
        val nextAlbum = player.getMediaItemAt(nextIndex).mediaMetadata?.albumTitle?.toString()?.trim()
        return !currentAlbum.isNullOrBlank() &&
            !currentAlbum.equals("Online", ignoreCase = true) &&
            !currentAlbum.equals("YouTube Music", ignoreCase = true) &&
            !currentAlbum.equals("Downloads", ignoreCase = true) &&
            currentAlbum == nextAlbum
    }

    internal fun rebindListenerToActivePlayer(
        newActivePlayer: ExoPlayer,
        crossfadeSecondsProvider: () -> Float = {
            if (MyPlayerAudioFxDspBridge.crossfadeEnabled) MyPlayerAudioFxDspBridge.crossfadeSeconds else 5f
        }
    ) {
        transitionListener?.let { old ->
            runCatching { attachedPlayer?.removeListener(old) }
        }
        attachedPlayer = newActivePlayer
        val listener = object : Player.Listener {
            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                transitionEpoch++
                if (!isCrossfading) {
                    newActivePlayer.volume = 1.0f
                    deckFactory.crossmixProcessorFor(newActivePlayer)?.clear()
                }
            }

            override fun onPositionDiscontinuity(
                oldPosition: Player.PositionInfo,
                newPosition: Player.PositionInfo,
                reason: Int
            ) {
                if (reason == Player.DISCONTINUITY_REASON_SEEK &&
                    oldPosition.mediaItemIndex == newPosition.mediaItemIndex
                ) {
                    val dur = newActivePlayer.duration
                    val fadeWin = (crossfadeSecondsProvider().coerceIn(1f, 12f) * 1000f).toLong()
                    if (!isCrossfading && dur > 0L && (dur - newPosition.positionMs) > fadeWin) {
                        handledOutgoingKey = null
                        newActivePlayer.volume = 1.0f
                    }
                }
            }
        }
        transitionListener = listener
        newActivePlayer.addListener(listener)
    }

    /**
     * Triggers a dual-deck MyPlayer crossfade for a local multi-item queue skip (`seekToNext` / `seekToPrevious`)
     * when Blend Manual Skips is enabled. Returns `true` if the crossfade handled the transition.
     */
    fun tryManualMultiItemSkipCrossfade(
        scope: CoroutineScope,
        host: MyPlayerCrossfadeHost,
        outgoingPlayer: ExoPlayer,
        targetIndex: Int
    ): Boolean {
        // Manual song changes/skips always switch directly without crossfade;
        // crossfade is reserved strictly for automatic end-of-track transitions.
        return false
    }

    /**
     * Called by [MusicService]'s ForwardingPlayer when `setMediaItems(...)` arrives from
     * [MusicController] during an online crossfade transition (or when manual Blend Skips is enabled).
     *
     * Keeps [outgoingPlayer] playing untouched until [incomingPlayer] reaches `STATE_READY`, `isPlaying`,
     * and actively advancing frames, then promotes [incomingPlayer] and runs the equal-power ramp.
     */
    fun interceptIncomingMediaItemsForCrossfade(
        scope: CoroutineScope,
        host: MyPlayerCrossfadeHost,
        outgoingPlayer: ExoPlayer,
        mediaItems: List<MediaItem>,
        startIndex: Int,
        startPositionMs: Long
    ): ExoPlayer {
        lastInterceptedSetMediaItemsMs = SystemClock.elapsedRealtime()
        onlineInterceptTimeoutJob?.cancel()
        onlineInterceptTimeoutJob = null
        awaitingOnlineCrossfadeNext = false

        // If a previous crossfade was still running, release its outgoing deck first
        fadingOutgoingPlayer?.let { prevOut ->
            if (prevOut !== outgoingPlayer) {
                cleanupOutgoingDeck(prevOut, host)
            }
        }
        pendingIncomingPlayer?.let { stalePending ->
            deckFactory.releaseExoPlayerDeck(stalePending)
            pendingIncomingPlayer = null
        }

        val style = MyPlayerAudioFxDspBridge.crossmixStyle
        val incomingPlayer = deckFactory.createExoPlayerDeck(isPrimary = false)
        val inProcessor = deckFactory.crossmixProcessorFor(incomingPlayer)

        incomingPlayer.playbackParameters = outgoingPlayer.playbackParameters
        incomingPlayer.repeatMode = outgoingPlayer.repeatMode
        incomingPlayer.shuffleModeEnabled = outgoingPlayer.shuffleModeEnabled
        incomingPlayer.volume = 0.0f
        inProcessor?.arm(MyPlayerCrossmixRole.Incoming, style, initialProgress = 0f)

        val safeIndex = if (startIndex in mediaItems.indices) startIndex else 0
        val safePos = if (startPositionMs == C.TIME_UNSET || startPositionMs < 0L) 0L else startPositionMs
        incomingPlayer.setMediaItems(mediaItems, safeIndex, safePos)
        incomingPlayer.prepare()
        incomingPlayer.playWhenReady = true
        incomingPlayer.play()

        isCrossfading = true
        pendingIncomingPlayer = incomingPlayer
        fadingOutgoingPlayer = outgoingPlayer
        outgoingPlayer.pauseAtEndOfMediaItems = true

        val fadeDurationMs = pendingFadeDurationMs.coerceIn(1_500L, 12_000L)
        activeRampJob?.cancel()
        activeRampJob = scope.launch(Dispatchers.Main.immediate) {
            runMyPlayerDualDeckRamp(
                host = host,
                outgoingPlayer = outgoingPlayer,
                incomingPlayer = incomingPlayer,
                requestedDurationMs = fadeDurationMs,
                style = style
            )
        }
        return incomingPlayer
    }

    /**
     * Multi-item queue crossfade (e.g., local / downloaded playlist already inside [outgoingPlayer]):
     * Pre-buffers [targetNextIndex] on a new full-DSP [incomingPlayer] deck while [outgoingPlayer]
     * keeps playing untouched at 1.0f, then promotes and runs the MyPlayer crossfade ramp once ready.
     */
    private fun prepareAutoMixOrMixItAsync(
        scope: CoroutineScope,
        outgoingKey: String,
        outgoingItem: MediaItem,
        outgoingDurationMs: Long,
        incomingItem: MediaItem,
    ) {
        preparingKey = outgoingKey
        preparePlanJob?.cancel()
        preparePlanJob = scope.launch(Dispatchers.IO) {
            try {
                val outId = outgoingItem.mediaId
                val inId = incomingItem.mediaId
                val customTransition = activePlaylistId?.takeIf { activePlaylistMixItEnabled }?.let { pid ->
                    runCatching { playlistTransitionDao.getTransitionSync(pid, outId, inId) }.getOrNull()
                }
                val outAnalysis = runCatching { analysisRepository.analyze(outgoingItem, wholeTrack = true) }.getOrNull()
                val inAnalysis = runCatching { analysisRepository.analyze(incomingItem, wholeTrack = customTransition != null) }.getOrNull()

                val outTitle = outgoingItem.mediaMetadata.title?.toString().orEmpty()
                val outArtist = outgoingItem.mediaMetadata.artist?.toString().orEmpty()
                val inTitle = incomingItem.mediaMetadata.title?.toString().orEmpty()
                val inArtist = incomingItem.mediaMetadata.artist?.toString().orEmpty()

                val outLyrics = runCatching {
                    cachedLyricsDao.getLyricsForSongOrMetadata(outId, outTitle, outArtist)?.syncedLyrics
                }.getOrNull()
                val inLyrics = runCatching {
                    cachedLyricsDao.getLyricsForSongOrMetadata(inId, inTitle, inArtist)?.syncedLyrics
                }.getOrNull()

                val plan = when {
                    customTransition != null -> MixItPlanner.buildPlan(
                        transition = customTransition,
                        outDurationMs = outgoingDurationMs,
                        inDurationMs = (inAnalysis?.analyzedMs ?: 180_000L),
                        outAnalysis = outAnalysis,
                        inAnalysis = inAnalysis,
                    )
                    autoMixProEnabled -> CrossmixPlanner.plan(
                        outgoing = CrossmixTrackInput(outId, outgoingDurationMs, outAnalysis, outLyrics),
                        incoming = CrossmixTrackInput(inId, inAnalysis?.analyzedMs ?: 180_000L, inAnalysis, inLyrics),
                        settings = CrossmixSettings.Default,
                    )
                    else -> null
                } ?: return@launch

                val keyOut = outAnalysis?.let {
                    if (it.key != null) AutoMixCamelotClassifier.parseToCamelotKey(it.key) else CamelotKey.UNKNOWN
                } ?: CamelotKey.UNKNOWN
                val keyIn = inAnalysis?.let {
                    if (it.key != null) AutoMixCamelotClassifier.parseToCamelotKey(it.key) else CamelotKey.UNKNOWN
                } ?: CamelotKey.UNKNOWN
                val harmonic = if (keyOut.isValid && keyIn.isValid) {
                    AutoMixCamelotClassifier.evaluateCompatibility(keyOut, keyIn)
                } else null

                val prepared = PreparedTransition(
                    key = outgoingKey,
                    plan = plan,
                    outAnalysis = outAnalysis,
                    inAnalysis = inAnalysis,
                    keyPairLabel = harmonic?.keyPairLabel,
                    harmonicTier = harmonic?.tier,
                    isCustomMixIt = customTransition != null,
                )
                preparedTransition = prepared

                val durMs = (plan.effectiveLengthBeats * plan.outBeatMs).toLong().coerceIn(1_500L, 28_000L)
                _automixTelemetry.value = AutoMixTelemetry(
                    phase = AutoMixPhase.ARMED,
                    styleLabel = plan.displayLabel,
                    syncedBpm = outAnalysis?.bpm?.toDouble(),
                    outgoingBpm = outAnalysis?.bpm?.toDouble(),
                    incomingBpm = inAnalysis?.bpm?.toDouble(),
                    keyPairLabel = harmonic?.keyPairLabel,
                    harmonicTier = harmonic?.tier,
                    isVocalProtected = plan.yieldAmount > 0.01f,
                    isCustomMixIt = customTransition != null,
                    bars = (plan.lengthBeats / 4).takeIf { it >= 1 },
                    blendProgress = 0f,
                    transitionDurationMs = durMs,
                    cueOutMs = plan.outStartMs,
                    cueInMs = plan.inStartMs,
                    outgoingTitle = outTitle.ifBlank { "Track 1" },
                    outgoingArtist = outArtist,
                    outgoingArtUri = outgoingItem.mediaMetadata.artworkUri?.toString(),
                    outgoingDurationMs = outgoingDurationMs,
                    outgoingWaveform = outAnalysis?.waveform ?: FloatArray(0),
                    incomingTitle = inTitle.ifBlank { "Track 2" },
                    incomingArtist = inArtist,
                    incomingArtUri = incomingItem.mediaMetadata.artworkUri?.toString(),
                    incomingDurationMs = inAnalysis?.analyzedMs ?: 0L,
                    incomingWaveform = inAnalysis?.waveform ?: FloatArray(0),
                )
            } finally {
                if (preparingKey == outgoingKey) preparingKey = null
            }
        }
    }

    private fun startMultiItemDeckCrossfade(
        scope: CoroutineScope,
        host: MyPlayerCrossfadeHost,
        outgoingPlayer: ExoPlayer,
        targetNextIndex: Int,
        fadeDurationMs: Long,
        prepared: PreparedTransition? = null,
    ) {
        if (isCrossfading) return
        isCrossfading = true

        pendingIncomingPlayer?.let { stalePending ->
            deckFactory.releaseExoPlayerDeck(stalePending)
            pendingIncomingPlayer = null
        }

        val plan = prepared?.plan
        val style = MyPlayerAudioFxDspBridge.crossmixStyle
        val items = (0 until outgoingPlayer.mediaItemCount).map { outgoingPlayer.getMediaItemAt(it) }
        val incomingPlayer = deckFactory.createExoPlayerDeck(isPrimary = false)
        val inProcessor = deckFactory.crossmixProcessorFor(incomingPlayer)

        val inStartMs = plan?.inStartMs ?: 0L
        val targetInSpeed = if (plan != null && plan.beatMatched) plan.inSpeed else outgoingPlayer.playbackParameters.speed
        incomingPlayer.playbackParameters = androidx.media3.common.PlaybackParameters(targetInSpeed.coerceIn(0.85f, 1.18f), 1f)
        incomingPlayer.repeatMode = outgoingPlayer.repeatMode
        incomingPlayer.shuffleModeEnabled = outgoingPlayer.shuffleModeEnabled

        if (plan != null && inProcessor != null) {
            incomingPlayer.volume = 1.0f
            inProcessor.arm(
                MyPlayerCrossmixAudioProcessor.Script(
                    role = CrossmixRole.Incoming,
                    style = plan.style,
                    variation = plan.variation,
                    lengthBeats = plan.effectiveLengthBeats,
                    anchorMs = plan.inMediaAt(0f),
                    mediaPerBeatMs = plan.inMediaPerBeat,
                    musicalBeatMs = plan.inMediaPerBeat,
                    endBeat = plan.inSettledBeat,
                    calibrationMs = inStartMs.toDouble(),
                    calibrationNanos = System.nanoTime(),
                    yieldAmount = plan.yieldAmount,
                    swapBeat = plan.effectiveSwapBeat,
                    mixIt = plan.mixIt,
                )
            )
        } else {
            incomingPlayer.volume = 0.0f
            inProcessor?.arm(MyPlayerCrossmixRole.Incoming, style, initialProgress = 0f)
        }

        incomingPlayer.setMediaItems(items, targetNextIndex, inStartMs)
        incomingPlayer.prepare()
        incomingPlayer.playWhenReady = true
        incomingPlayer.play()

        pendingIncomingPlayer = incomingPlayer
        fadingOutgoingPlayer = outgoingPlayer
        outgoingPlayer.pauseAtEndOfMediaItems = true

        activeRampJob?.cancel()
        activeRampJob = scope.launch(Dispatchers.Main.immediate) {
            runMyPlayerDualDeckRamp(
                host = host,
                outgoingPlayer = outgoingPlayer,
                incomingPlayer = incomingPlayer,
                requestedDurationMs = fadeDurationMs,
                style = style,
                prepared = prepared,
            )
        }
    }

    private suspend fun runMyPlayerDualDeckRamp(
        host: MyPlayerCrossfadeHost,
        outgoingPlayer: ExoPlayer,
        incomingPlayer: ExoPlayer,
        requestedDurationMs: Long,
        style: MyPlayerCrossmixStyle,
        prepared: PreparedTransition? = null,
    ) {
        val outProcessor = deckFactory.crossmixProcessorFor(outgoingPlayer)
        val inProcessor = deckFactory.crossmixProcessorFor(incomingPlayer)
        var promoted = false
        var rampAborted = false
        var followListener: Player.Listener? = null
        val startOutgoingVolume = outgoingPlayer.volume.coerceIn(0.1f, 1.0f)

        try {
            // Phase 1: Wait silently while outgoingPlayer remains the promoted active player
            var waitedMs = 0L
            var initialPos = -1L
            var incomingHeard = false
            while (waitedMs < INCOMING_START_WAIT_MS) {
                if (host.activePlayer !== outgoingPlayer || incomingPlayer.playerError != null) return
                if (incomingPlayer.playbackState == Player.STATE_READY && incomingPlayer.isPlaying) {
                    val pos = incomingPlayer.currentPosition
                    if ((initialPos >= 0L && (pos > initialPos || pos > 20L)) ||
                        (outgoingPlayer.playbackState == Player.STATE_ENDED && pos >= 0L)
                    ) {
                        incomingHeard = true
                        break
                    }
                    if (initialPos < 0L) {
                        initialPos = pos
                    }
                }
                delay(CROSSFADE_FRAME_MS)
                waitedMs += CROSSFADE_FRAME_MS
            }

            if (!incomingHeard) {
                inProcessor?.clear()
                return
            }

            // Phase 2: Incoming track is producing audio — promote it cleanly & attach listeners
            transitionEpoch++
            pendingIncomingPlayer = null
            host.promoteIncomingDeck(incoming = incomingPlayer, outgoing = outgoingPlayer)
            rebindListenerToActivePlayer(incomingPlayer)
            promoted = true

            followListener = object : Player.Listener {
                private fun syncPlayPause() {
                    if (!isCrossfading || fadingOutgoingPlayer !== outgoingPlayer) {
                        incomingPlayer.removeListener(this)
                        return
                    }
                    if (!incomingPlayer.playWhenReady) {
                        if (outgoingPlayer.isPlaying) outgoingPlayer.pause()
                    } else {
                        val outFinished = outgoingPlayer.playbackState == Player.STATE_ENDED ||
                            (outgoingPlayer.duration > 0L && outgoingPlayer.currentPosition >= outgoingPlayer.duration - 150L)
                        if (!outFinished && !outgoingPlayer.playWhenReady) {
                            outgoingPlayer.play()
                        }
                    }
                }

                override fun onIsPlayingChanged(isPlaying: Boolean) = syncPlayPause()
                override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) = syncPlayPause()
            }.also { incomingPlayer.addListener(it) }

            val plan = prepared?.plan
            val outRemMs = if (outgoingPlayer.duration > 0L) {
                (outgoingPlayer.duration - outgoingPlayer.currentPosition).coerceAtLeast(800L)
            } else {
                requestedDurationMs
            }
            val effectiveDurationMs = minOf(requestedDurationMs, outRemMs).coerceAtLeast(800L)
            val scripted = plan != null && outProcessor != null && inProcessor != null

            if (scripted && plan != null && outProcessor != null && inProcessor != null) {
                val outPos = outgoingPlayer.currentPosition.coerceAtLeast(0L)
                val effectiveOutSpeed = if (plan.beatMatched) plan.outSpeed.coerceIn(0.88f, 1.15f) else outgoingPlayer.playbackParameters.speed
                outgoingPlayer.playbackParameters = androidx.media3.common.PlaybackParameters(effectiveOutSpeed, 1f)
                outProcessor.arm(
                    MyPlayerCrossmixAudioProcessor.Script(
                        role = CrossmixRole.Outgoing,
                        style = plan.style,
                        variation = plan.variation,
                        lengthBeats = plan.effectiveLengthBeats,
                        anchorMs = outPos.toDouble(),
                        mediaPerBeatMs = plan.outBeatMs,
                        musicalBeatMs = plan.outBeatMs,
                        endBeat = plan.effectiveLengthBeats + plan.effectiveTailBeats,
                        calibrationMs = outPos.toDouble(),
                        calibrationNanos = System.nanoTime(),
                        yieldAmount = plan.yieldAmount,
                        swapBeat = plan.effectiveSwapBeat,
                        mixIt = plan.mixIt,
                    )
                )
                outgoingPlayer.volume = 1.0f
                incomingPlayer.volume = 1.0f
            } else {
                outProcessor?.arm(MyPlayerCrossmixRole.Outgoing, style, initialProgress = 0f)
            }

            telemetryClearJob?.cancel()
            val baseTelemetry = _automixTelemetry.value.takeIf { it.phase == AutoMixPhase.ARMED }
                ?: AutoMixTelemetry(
                    phase = AutoMixPhase.BLENDING,
                    styleLabel = plan?.displayLabel ?: style.label,
                    syncedBpm = prepared?.outAnalysis?.bpm?.toDouble(),
                    outgoingBpm = prepared?.outAnalysis?.bpm?.toDouble(),
                    incomingBpm = prepared?.inAnalysis?.bpm?.toDouble(),
                    keyPairLabel = prepared?.keyPairLabel,
                    harmonicTier = prepared?.harmonicTier,
                    isVocalProtected = (plan?.yieldAmount ?: 0f) > 0.01f,
                    isCustomMixIt = prepared?.isCustomMixIt == true,
                    transitionDurationMs = effectiveDurationMs,
                    outgoingTitle = outgoingPlayer.currentMediaItem?.mediaMetadata?.title?.toString() ?: "Track 1",
                    outgoingArtist = outgoingPlayer.currentMediaItem?.mediaMetadata?.artist?.toString().orEmpty(),
                    outgoingArtUri = outgoingPlayer.currentMediaItem?.mediaMetadata?.artworkUri?.toString(),
                    outgoingDurationMs = outgoingPlayer.duration.coerceAtLeast(0L),
                    incomingTitle = incomingPlayer.currentMediaItem?.mediaMetadata?.title?.toString() ?: "Track 2",
                    incomingArtist = incomingPlayer.currentMediaItem?.mediaMetadata?.artist?.toString().orEmpty(),
                    incomingArtUri = incomingPlayer.currentMediaItem?.mediaMetadata?.artworkUri?.toString(),
                    incomingDurationMs = incomingPlayer.duration.coerceAtLeast(0L),
                )
            _automixTelemetry.value = baseTelemetry.copy(phase = AutoMixPhase.BLENDING, blendProgress = 0f)

            var heardMs = 0L
            var lastClock = SystemClock.elapsedRealtime()
            var lastPosition = incomingPlayer.currentPosition

            while (heardMs < effectiveDurationMs) {
                delay(CROSSFADE_FRAME_MS)
                if (host.activePlayer !== incomingPlayer) break
                if (outgoingPlayer.playbackState == Player.STATE_ENDED) break

                val now = SystemClock.elapsedRealtime()
                val position = incomingPlayer.currentPosition
                val wallMs = (now - lastClock).coerceAtLeast(0L)
                val movedMs = position - lastPosition
                val speed = incomingPlayer.playbackParameters.speed.takeIf { it > 0f } ?: 1f

                heardMs += when {
                    movedMs in 0L..(wallMs * 4L + 250L) -> (movedMs / speed).toLong()
                    incomingPlayer.isPlaying -> wallMs
                    else -> 0L
                }
                lastClock = now
                lastPosition = position

                val progress = (heardMs.toFloat() / effectiveDurationMs.toFloat()).coerceIn(0f, 1f)
                _automixTelemetry.value = _automixTelemetry.value.copy(blendProgress = progress)

                if (scripted) {
                    // Beat-lock fine phase compensation when beat grid differs subtly from player clock
                    if (plan != null && !outProcessor!!.currentBeat.isNaN() && !inProcessor!!.currentBeat.isNaN()) {
                        val beatDelta = (inProcessor.currentBeat - outProcessor.currentBeat).toDouble()
                        val errMs = beatDelta * plan.inMediaPerBeat
                        if (errMs in -350.0..350.0) {
                            inProcessor.setBeatLockDelay(maxOf(0.0, errMs))
                        }
                    }
                } else {
                    outProcessor?.updateProgress(progress)
                    inProcessor?.updateProgress(progress)

                    val (outGain, inGain) = antiClipMixGains(progress)
                    outgoingPlayer.volume = (startOutgoingVolume * outGain).coerceIn(0f, 1f)
                    incomingPlayer.volume = inGain.coerceIn(0f, 1f)
                }
            }

            inProcessor?.finish()
            incomingPlayer.volume = 1.0f
            if (plan != null && abs(incomingPlayer.playbackParameters.speed - 1.0f) > 0.002f) {
                incomingPlayer.playbackParameters = androidx.media3.common.PlaybackParameters.DEFAULT
            }
            _automixTelemetry.value = _automixTelemetry.value.copy(
                phase = AutoMixPhase.MIX_COMPLETED,
                blendProgress = 1f,
            )
            telemetryClearJob = CoroutineScope(Dispatchers.Main).launch {
                delay(3_200L)
                if (_automixTelemetry.value.phase == AutoMixPhase.MIX_COMPLETED) {
                    _automixTelemetry.value = AutoMixTelemetry()
                }
            }
        } catch (ce: kotlinx.coroutines.CancellationException) {
            rampAborted = true
            throw ce
        } finally {
            followListener?.let { runCatching { incomingPlayer.removeListener(it) } }
            pendingIncomingPlayer = null
            if (promoted) {
                if (rampAborted) {
                    // User manually skipped/switched track: silence outgoing deck immediately (zero background overlap)
                    runCatching {
                        outgoingPlayer.volume = 0f
                        outgoingPlayer.playWhenReady = false
                        outgoingPlayer.pause()
                    }
                    cleanupOutgoingDeck(outgoingPlayer, host)
                } else {
                    outProcessor?.fadeOutNow()
                    delay(65L)
                    cleanupOutgoingDeck(outgoingPlayer, host)
                }
                if (host.activePlayer === incomingPlayer) {
                    inProcessor?.finish()
                    incomingPlayer.volume = 1.0f
                }
            } else {
                deckFactory.releaseExoPlayerDeck(incomingPlayer)
                outgoingPlayer.pauseAtEndOfMediaItems = false
                outgoingPlayer.volume = startOutgoingVolume
                if (fadingOutgoingPlayer === outgoingPlayer) {
                    fadingOutgoingPlayer = null
                }
                isCrossfading = false
                if (!rampAborted) {
                    val active = host.activePlayer
                    if (active === outgoingPlayer) {
                        if (didOutgoingReachEndDuringUnpromotedCrossfade(
                                active.playbackState,
                                active.duration,
                                active.currentPosition
                            )
                        ) {
                            if (active.hasNextMediaItem()) {
                                active.seekToNext()
                                active.playWhenReady = true
                                active.play()
                            } else {
                                host.requestNextTrackFromController()
                            }
                        } else if (!active.playWhenReady && active.playbackState == Player.STATE_READY) {
                            active.playWhenReady = true
                            active.play()
                        }
                    }
                }
            }
            isCrossfading = false
        }
    }

    fun abortActiveCrossfade(scope: CoroutineScope? = null) {
        onlineInterceptTimeoutJob?.cancel()
        onlineInterceptTimeoutJob = null
        awaitingOnlineCrossfadeNext = false
        activeRampJob?.cancel()
        activeRampJob = null
        isCrossfading = false

        val cleanupOnMain = {
            val pending = pendingIncomingPlayer
            pendingIncomingPlayer = null
            val out = fadingOutgoingPlayer
            fadingOutgoingPlayer = null

            val host = attachedHost
            val active = host?.activePlayer
            active?.let {
                deckFactory.crossmixProcessorFor(it)?.finish()
                it.pauseAtEndOfMediaItems = false
                it.volume = 1.0f
            }
            if (pending != null && pending !== active) {
                runCatching {
                    pending.volume = 0f
                    pending.playWhenReady = false
                    pending.pause()
                    pending.stop()
                }
                deckFactory.releaseExoPlayerDeck(pending)
            }

            if (out != null && out !== active) {
                // Immediately silence & pause outgoing deck so the skipped song never keeps playing in background
                runCatching {
                    out.volume = 0f
                    out.playWhenReady = false
                    out.pause()
                    out.stop()
                }
                deckFactory.crossmixProcessorFor(out)?.fadeOutNow()
                cleanupOutgoingDeck(out, host)
            }

            if (active != null) {
                deckFactory.releaseAllDecksExcept(active)
            }
        }

        if (Looper.myLooper() == Looper.getMainLooper()) {
            cleanupOnMain()
        } else {
            Handler(Looper.getMainLooper()).postAtFrontOfQueue(cleanupOnMain)
        }
    }

    private fun cleanupOutgoingDeck(outgoing: ExoPlayer?, host: MyPlayerCrossfadeHost?) {
        if (outgoing == null) return
        if (fadingOutgoingPlayer === outgoing) {
            fadingOutgoingPlayer = null
        }
        host?.onOutgoingDeckReleased(outgoing)
        deckFactory.releaseExoPlayerDeck(outgoing)
    }

    /**
     * 3. DOWNLOAD SYNCED LYRICS (.lrc companion file from LRCLIB next to downloaded audio)
     */
    suspend fun downloadLrcCompanionFile(
        trackTitle: String,
        artistName: String,
        durationSeconds: Long,
        targetAudioFile: File
    ): File? = withContext(Dispatchers.IO) {
        runCatching {
            val t = URLEncoder.encode(trackTitle, "UTF-8")
            val a = URLEncoder.encode(artistName, "UTF-8")
            val url = "https://lrclib.net/api/get?track_name=$t&artist_name=$a&duration=$durationSeconds"
            val req = Request.Builder().url(url).header("User-Agent", "MyPlayer/${com.myplayer.app.BuildConfig.VERSION_NAME}").build()

            okHttpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@withContext null
                val json = JSONObject(resp.body?.string() ?: return@withContext null)
                val syncedLyrics = json.optString("syncedLyrics").takeIf { it.isNotBlank() }
                    ?: json.optString("plainLyrics").takeIf { it.isNotBlank() }
                    ?: return@withContext null

                val lrcFile = File(targetAudioFile.parentFile, "${targetAudioFile.nameWithoutExtension}.lrc")
                lrcFile.writeText(syncedLyrics)
                lrcFile
            }
        }.getOrNull()
    }

    /**
     * 4. BACKGROUND PLAYBACK (Check & Request Battery Optimization Exemption)
     */
    fun isBatteryUnrestricted(): Boolean {
        val pm = context.getSystemService(Context.POWER_SERVICE) as PowerManager
        return pm.isIgnoringBatteryOptimizations(context.packageName)
    }

    @SuppressLint("BatteryLife")
    fun buildBatteryExemptionIntent(): Intent {
        return Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
            data = Uri.parse("package:${context.packageName}")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    fun release() {
        crossfadeMonitorJob?.cancel()
        crossfadeMonitorJob = null
        preparePlanJob?.cancel()
        preparePlanJob = null
        telemetryClearJob?.cancel()
        telemetryClearJob = null
        _automixTelemetry.value = AutoMixTelemetry()
        abortActiveCrossfade(null)
        runCatching { analysisRepository.release() }
        transitionListener?.let { oldListener ->
            runCatching { attachedPlayer?.removeListener(oldListener) }
        }
        transitionListener = null
        attachedPlayer = null
        attachedHost = null
    }
}
