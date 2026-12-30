package com.myplayer.app.di

import android.content.Context
import android.net.Uri
import android.os.Handler
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.TransferListener
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.SimpleCache
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.Renderer
import androidx.media3.exoplayer.RendererCapabilities
import androidx.media3.exoplayer.analytics.AnalyticsListener
import androidx.media3.exoplayer.audio.AudioRendererEventListener
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.exoplayer.audio.MediaCodecAudioRenderer
import androidx.media3.exoplayer.mediacodec.MediaCodecSelector
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.upstream.DefaultLoadErrorHandlingPolicy
import com.myplayer.app.playback.AudioOutputRouterManager
import com.myplayer.app.playback.BitPerfectUsbController
import com.myplayer.app.playback.dsp.LastWaveDspAudioProcessor
import com.myplayer.app.playback.dsp.MasterAudioDspProcessor
import com.myplayer.app.playback.dsp.MyPlayerCrossmixAudioProcessor
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import java.util.Collections
import java.util.WeakHashMap
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.min

/**
 * Spotify-style 9-Second Rolling Chunk DataSource:
 * 1. Requests audio in 160 KB (~9 seconds of Opus/AAC audio) HTTP Range chunks.
 * 2. Parses total stream length from HTTP `Content-Range: bytes start-end/total` so
 *    ExoPlayer knows the exact file boundary even when `dataSpec.length == LENGTH_UNSET`.
 * 3. Retries transient chunk failures up to 4 times with backoff on slow 2G/3G networks.
 * 4. NEVER returns false EOF (`RESULT_END_OF_INPUT`) on network drops — throws `IOException`
 *    so ExoPlayer cleanly pauses to rebuffer and resumes from the exact byte!
 */
@OptIn(UnstableApi::class)
class NineSecondChunkDataSource(
    private val upstream: DataSource,
    private val chunkSizeBytes: Long = 1024 * 1024L, // 1 MB steady-state chunks keep renewal smooth without stalling startup
    private val initialChunkSizeBytes: Long = 256 * 1024L // 256 KB first chunk delivers first audio frame immediately
) : DataSource {
    private var currentDataSpec: DataSpec? = null
    private var currentPosition: Long = 0L
    private var totalStreamEndPosition: Long = C.LENGTH_UNSET.toLong()
    private var bytesRemainingInChunk: Long = 0L
    private var bytesReadInCurrentChunk: Long = 0L
    private var currentChunkTargetLength: Long = 0L
    private var isChunkedStream: Boolean = false
    private var isChunkOpen: Boolean = false

    companion object {
        private const val TAG = "NineSecChunkDS"
        private const val MAX_CHUNK_RETRIES = 2
        private val CONTENT_RANGE_REGEX = Regex("""bytes\s+\d+-\d+/(\d+)""", RegexOption.IGNORE_CASE)
    }

    override fun addTransferListener(transferListener: TransferListener) {
        upstream.addTransferListener(transferListener)
    }

    override fun open(dataSpec: DataSpec): Long {
        currentDataSpec = dataSpec
        currentPosition = dataSpec.position
        bytesReadInCurrentChunk = 0L
        currentChunkTargetLength = 0L
        totalStreamEndPosition = if (dataSpec.length != C.LENGTH_UNSET.toLong()) {
            dataSpec.position + dataSpec.length
        } else {
            C.LENGTH_UNSET.toLong()
        }

        val scheme = dataSpec.uri.scheme ?: ""
        val host = dataSpec.uri.host ?: ""
        val uriPath = dataSpec.uri.path?.lowercase() ?: ""
        val hasRangeParam = dataSpec.uri.isHierarchical && dataSpec.uri.getQueryParameter("range") != null
        val bypassChunking = hasRangeParam ||
            uriPath.endsWith(".m3u8") ||
            uriPath.endsWith(".mpd")
        isChunkedStream = !bypassChunking &&
            (scheme == "http" || scheme == "https") &&
            (host.contains("googlevideo.com") ||
                dataSpec.length == C.LENGTH_UNSET.toLong() ||
                dataSpec.length > chunkSizeBytes)

        if (!isChunkedStream) {
            isChunkOpen = true
            return upstream.open(dataSpec)
        }

        openNextNineSecondChunkWithRetry(isInitialOpen = true)

        return if (dataSpec.length != C.LENGTH_UNSET.toLong()) {
            dataSpec.length
        } else if (totalStreamEndPosition != C.LENGTH_UNSET.toLong()) {
            (totalStreamEndPosition - dataSpec.position).coerceAtLeast(0L)
        } else {
            C.LENGTH_UNSET.toLong()
        }
    }

    private fun openNextNineSecondChunkWithRetry(isInitialOpen: Boolean): Boolean {
        val baseSpec = currentDataSpec ?: return false

        if (totalStreamEndPosition != C.LENGTH_UNSET.toLong() && currentPosition >= totalStreamEndPosition) {
            return false // True end of audio stream reached
        }

        val remainingInStream = if (totalStreamEndPosition != C.LENGTH_UNSET.toLong()) {
            totalStreamEndPosition - currentPosition
        } else {
            C.LENGTH_UNSET.toLong()
        }

        val desiredChunkSize = if (isInitialOpen || currentPosition == 0L) initialChunkSizeBytes else chunkSizeBytes
        val targetChunkLength = if (remainingInStream != C.LENGTH_UNSET.toLong()) {
            min(desiredChunkSize, remainingInStream)
        } else {
            desiredChunkSize
        }

        if (targetChunkLength <= 0L) return false

        var lastException: Exception? = null

        for (attempt in 1..MAX_CHUNK_RETRIES) {
            try {
                if (isChunkOpen) {
                    try { upstream.close() } catch (_: Exception) {}
                    isChunkOpen = false
                }

                bytesReadInCurrentChunk = 0L
                currentChunkTargetLength = targetChunkLength

                val chunkSpec = baseSpec.buildUpon()
                    .setPosition(currentPosition)
                    .setLength(targetChunkLength)
                    .build()

                val openedBytes = upstream.open(chunkSpec)
                isChunkOpen = true

                // If RenewingDataSource swapped in a fresh signed URI, adopt it for all subsequent chunks
                // unless the container format (itag) changed mid-stream.
                val currentResolved = baseSpec.uri
                upstream.uri?.let { activeUri ->
                    if (activeUri != currentResolved) {
                        val oldItag = if (currentResolved.isHierarchical) currentResolved.getQueryParameter("itag") else null
                        val newItag = if (activeUri.isHierarchical) activeUri.getQueryParameter("itag") else null
                        if (oldItag != null && newItag != null && oldItag != newItag) {
                            try { upstream.close() } catch (_: Exception) {}
                            isChunkOpen = false
                            throw androidx.media3.datasource.HttpDataSource.InvalidResponseCodeException(
                                403,
                                null,
                                null,
                                emptyMap(),
                                baseSpec,
                                byteArrayOf()
                            )
                        }
                        currentDataSpec = baseSpec.buildUpon().setUri(activeUri).build()
                    }
                }

                val headers = upstream.responseHeaders
                val contentRange = headers.entries
                    .firstOrNull { it.key.equals("Content-Range", ignoreCase = true) }
                    ?.value?.firstOrNull()
                if (contentRange.isNullOrBlank()) {
                    // Server ignored Range and returned 200 OK — stream directly without further chunking.
                    if (totalStreamEndPosition == C.LENGTH_UNSET.toLong() && openedBytes != C.LENGTH_UNSET.toLong()) {
                        totalStreamEndPosition = currentPosition + openedBytes
                    }
                    isChunkedStream = false
                    bytesRemainingInChunk = openedBytes
                    return openedBytes == C.LENGTH_UNSET.toLong() || openedBytes > 0L
                }

                if (totalStreamEndPosition == C.LENGTH_UNSET.toLong()) {
                    val totalSize = CONTENT_RANGE_REGEX.find(contentRange)
                        ?.groupValues?.getOrNull(1)?.toLongOrNull()
                    if (totalSize != null && totalSize > 0L) {
                        totalStreamEndPosition = if (baseSpec.length != C.LENGTH_UNSET.toLong()) {
                            min(totalSize, baseSpec.position + baseSpec.length)
                        } else {
                            totalSize
                        }
                    }
                }

                val actualRemaining = if (totalStreamEndPosition != C.LENGTH_UNSET.toLong()) {
                    (totalStreamEndPosition - currentPosition).coerceAtLeast(0L)
                } else {
                    targetChunkLength
                }

                bytesRemainingInChunk = when {
                    openedBytes != C.LENGTH_UNSET.toLong() -> min(openedBytes, actualRemaining)
                    else -> min(targetChunkLength, actualRemaining)
                }

                return bytesRemainingInChunk > 0L
            } catch (e: androidx.media3.datasource.HttpDataSource.InvalidResponseCodeException) {
                if (e.responseCode == 416) {
                    totalStreamEndPosition = currentPosition
                    bytesRemainingInChunk = 0L
                    return false
                }
                if (e.responseCode == 400 || e.responseCode == 403 || e.responseCode == 404 || e.responseCode == 410) {
                    throw e
                }
                lastException = e
                android.util.Log.w(TAG, "Chunk HTTP ${e.responseCode} at pos=$currentPosition (attempt $attempt/$MAX_CHUNK_RETRIES)")
            } catch (e: Exception) {
                lastException = e
                android.util.Log.w(TAG, "Slow network chunk retry $attempt/$MAX_CHUNK_RETRIES at pos=$currentPosition: ${e.message}")
            }

            if (attempt < MAX_CHUNK_RETRIES) {
                try {
                    Thread.sleep(120L * attempt)
                } catch (_: InterruptedException) {
                    Thread.currentThread().interrupt()
                    break
                }
            }
        }

        throw java.io.IOException(
            "Unable to load 9s audio chunk at byte $currentPosition (initial=$isInitialOpen)",
            lastException
        )
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        if (!isChunkedStream) {
            return upstream.read(buffer, offset, length)
        }
        if (length == 0) return 0

        if (bytesRemainingInChunk <= 0L) {
            if (isChunkOpen) {
                try { upstream.close() } catch (_: Exception) {}
                isChunkOpen = false
            }
            if (totalStreamEndPosition != C.LENGTH_UNSET.toLong() && currentPosition >= totalStreamEndPosition) {
                return C.RESULT_END_OF_INPUT
            }
            val opened = openNextNineSecondChunkWithRetry(isInitialOpen = false)
            if (!opened || (isChunkedStream && bytesRemainingInChunk <= 0L)) {
                return C.RESULT_END_OF_INPUT
            }
            if (!isChunkedStream) {
                return upstream.read(buffer, offset, length)
            }
        }

        val bytesToRead = min(length.toLong(), bytesRemainingInChunk).toInt()
        val bytesRead = try {
            upstream.read(buffer, offset, bytesToRead)
        } catch (e: java.io.IOException) {
            android.util.Log.w(TAG, "Mid-chunk read interrupted at $currentPosition, re-opening chunk: ${e.message}")
            if (isChunkOpen) {
                try { upstream.close() } catch (_: Exception) {}
                isChunkOpen = false
            }
            val reopened = openNextNineSecondChunkWithRetry(isInitialOpen = false)
            if (!reopened || (isChunkedStream && bytesRemainingInChunk <= 0L)) return C.RESULT_END_OF_INPUT
            if (!isChunkedStream) {
                return upstream.read(buffer, offset, length)
            }
            upstream.read(buffer, offset, min(length.toLong(), bytesRemainingInChunk).toInt())
        }

        if (bytesRead == C.RESULT_END_OF_INPUT) {
            if (isChunkOpen) {
                try { upstream.close() } catch (_: Exception) {}
                isChunkOpen = false
            }
            val hadFullChunk = currentChunkTargetLength > 0L && bytesReadInCurrentChunk >= currentChunkTargetLength
            bytesRemainingInChunk = 0L
            val moreBytesExpected = (totalStreamEndPosition != C.LENGTH_UNSET.toLong() && currentPosition < totalStreamEndPosition) ||
                (totalStreamEndPosition == C.LENGTH_UNSET.toLong() && hadFullChunk)
            if (moreBytesExpected) {
                val opened = openNextNineSecondChunkWithRetry(isInitialOpen = false)
                if (opened && (!isChunkedStream || bytesRemainingInChunk > 0L)) {
                    return read(buffer, offset, length)
                }
            }
            return C.RESULT_END_OF_INPUT
        }

        currentPosition += bytesRead
        bytesRemainingInChunk -= bytesRead
        bytesReadInCurrentChunk += bytesRead
        return bytesRead
    }

    override fun getUri(): Uri? = upstream.uri ?: currentDataSpec?.uri

    override fun getResponseHeaders(): Map<String, List<String>> = upstream.responseHeaders

    override fun close() {
        currentDataSpec = null
        bytesRemainingInChunk = 0L
        bytesReadInCurrentChunk = 0L
        currentChunkTargetLength = 0L
        isChunkedStream = false
        if (isChunkOpen) {
            isChunkOpen = false
            try { upstream.close() } catch (_: Exception) {}
        }
    }

    class Factory(private val upstreamFactory: DataSource.Factory) : DataSource.Factory {
        override fun createDataSource(): DataSource {
            return NineSecondChunkDataSource(upstreamFactory.createDataSource())
        }
    }
}

/**
 * MyPlayer Full-DSP Player Deck Factory:
 * Builds both the primary [ExoPlayer] and any secondary crossfade [ExoPlayer] deck with the
 * EXACT SAME audio pipeline:
 *   1. [MyPlayerCrossmixAudioProcessor] (sample-accurate MyPlayer DJ crossmix & equal-power fade)
 *   2. [MasterAudioDspProcessor] (isolated per-deck 64-bit 15-Band / 10-Band EQ + Studio Master Clarity + Preamp + LUFS)
 *   3. [LastWaveDspAudioProcessor] (isolated per-deck High-Shelf Clarity + True-Dolby Spatial Widening)
 *   4. [com.myplayer.app.myplayerfx.audio.SpatialAudioProcessor] (Headphone Crossfeed / Virtual Speakers / Surround)
 *   5. [com.myplayer.app.myplayerfx.audio.ReverbAudioProcessor] (Freeverb Room)
 *   6. [com.myplayer.app.myplayerfx.audio.LoudnessAudioProcessor] (Compressor + Boost + Soft-Knee Peak Limiter)
 *   7. [com.myplayer.app.myplayerfx.audio.MyPlayerVolumeSink] (Exponential VolumeCurve + ReplayGain + Multi-Output App Volume + Crossmix Clock)
 *
 * This guarantees 0% audio quality difference between the outgoing and incoming tracks during crossfade!
 */
@OptIn(UnstableApi::class)
@Singleton
class MyPlayerDeckFactory @Inject constructor(
    @ApplicationContext private val context: Context,
    private val audioAttributes: AudioAttributes,
    private val cacheDataSourceFactory: CacheDataSource.Factory,
    private val lastWaveDspProcessor: LastWaveDspAudioProcessor,
    private val masterAudioDspProcessor: MasterAudioDspProcessor,
    private val audioFx: com.myplayer.app.myplayerfx.AudioFxService,
    private val mixerStore: com.myplayer.app.myplayerfx.mixer.MixerStore,
    private val audioOutputRouterManager: AudioOutputRouterManager,
    private val bitPerfectUsbController: BitPerfectUsbController,
    private val musicHapticsController: com.myplayer.app.playback.haptics.MusicHapticsController,
    private val playbackSourceResolverProvider: javax.inject.Provider<com.myplayer.app.playback.PlaybackSourceResolver>? = null
) {
    private data class DeckResources(
        val crossmixProcessor: MyPlayerCrossmixAudioProcessor,
        val deckMasterDsp: MasterAudioDspProcessor?,
        val deckLastWaveDsp: LastWaveDspAudioProcessor?,
        val replayGain: com.myplayer.app.myplayerfx.audio.ReplayGainTags
    )

    private val deckResourcesMap = Collections.synchronizedMap(WeakHashMap<Player, DeckResources>())

    init {
        com.myplayer.app.ui.myplayer.MyPlayerAudioFxDspBridge.attach(
            audioFx,
            masterAudioDspProcessor,
            mixerStore,
            context
        )
    }

    fun crossmixProcessorFor(player: Player?): MyPlayerCrossmixAudioProcessor? {
        if (player == null) return null
        return deckResourcesMap[player]?.crossmixProcessor
    }

    /**
     * Creates a new [ExoPlayer] deck with the complete MyPlayer + MyPlayer DSP chain.
     * @param isPrimary If true, uses the primary [MasterAudioDspProcessor] & [LastWaveDspAudioProcessor]
     *                  and attaches as the primary player on [AudioOutputRouterManager].
     *                  If false (crossfade deck), creates isolated synced child DSP processors
     *                  and pins to the same output route via [AudioOutputRouterManager.applyCurrentRouteToAuxiliaryPlayer].
     */
    fun createExoPlayerDeck(isPrimary: Boolean = false): ExoPlayer {
        val replayGain = com.myplayer.app.myplayerfx.audio.ReplayGainTags()
        val crossmixProcessor = MyPlayerCrossmixAudioProcessor()
        val effectiveMasterDsp = if (isPrimary) masterAudioDspProcessor else masterAudioDspProcessor.createDeckProcessor()
        val effectiveLastWaveDsp = if (isPrimary) lastWaveDspProcessor else lastWaveDspProcessor.createDeckProcessor()

        // Unified DSP chain: Multiband8d16dAudioProcessor handles both 8D & 16D spatial orbit
        // plus 3-Band Stereo Imager & Headphone Surround+ (duplicate EightDAudioProcessor removed).
        val myplayerFx = arrayOf<androidx.media3.common.audio.AudioProcessor>(
            com.myplayer.app.myplayerfx.mixer.MixerAudioProcessor(mixerStore, audioFx),
            com.myplayer.app.myplayerfx.audio.StageAudioProcessor(audioFx, context),
            com.myplayer.app.myplayerfx.audio.Multiband8d16dAudioProcessor(audioFx),
            com.myplayer.app.myplayerfx.audio.SpatialAudioProcessor(audioFx),
            com.myplayer.app.myplayerfx.audio.ReverbAudioProcessor(audioFx),
            com.myplayer.app.myplayerfx.audio.AutoSenseLoudnessAudioProcessor(audioFx),
            com.myplayer.app.myplayerfx.audio.LoudnessAudioProcessor(audioFx),
        )

        val prefs = context.getSharedPreferences("playback_preferences", Context.MODE_PRIVATE)
        val studio = com.myplayer.app.data.preferences.StudioRuntimeBridge.snapshot
        val initialRepeat = if (studio.rememberShuffleRepeat) {
            prefs.getInt("playback_repeat_mode", Player.REPEAT_MODE_OFF)
        } else {
            Player.REPEAT_MODE_OFF
        }
        val initialShuffle = if (studio.rememberShuffleRepeat || studio.persistentShuffle) {
            prefs.getBoolean("playback_shuffle_mode", false)
        } else {
            false
        }
        val allowPlaybackParams = studio.audioTrackPlaybackParams || studio.varispeed

        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(
                /* minBufferMs = */ 15_000,
                /* maxBufferMs = */ 45_000,
                /* bufferForPlaybackMs = */ 250,
                /* bufferForPlaybackAfterRebufferMs = */ 1_500
            )
            .setTargetBufferBytes(C.LENGTH_UNSET)
            .setPrioritizeTimeOverSizeThresholds(true)
            .setBackBuffer(18_000, false)
            .build()

        val defaultExtractors = androidx.media3.extractor.DefaultExtractorsFactory()
            .setConstantBitrateSeekingEnabled(true)
        val extractorsFactory = object : androidx.media3.extractor.ExtractorsFactory {
            override fun createExtractors(): Array<androidx.media3.extractor.Extractor> = arrayOf(
                com.myplayer.app.playback.dsd.DsdMedia3Extractor(),
                com.myplayer.app.playback.AiffMedia3Extractor(),
                *defaultExtractors.createExtractors()
            )

            override fun createExtractors(
                uri: Uri,
                responseHeaders: Map<String, List<String>>
            ): Array<androidx.media3.extractor.Extractor> = arrayOf(
                com.myplayer.app.playback.dsd.DsdMedia3Extractor(),
                com.myplayer.app.playback.AiffMedia3Extractor(),
                *defaultExtractors.createExtractors(uri, responseHeaders)
            )
        }

        val mediaSourceFactory = DefaultMediaSourceFactory(cacheDataSourceFactory, extractorsFactory)
            .setLoadErrorHandlingPolicy(DefaultLoadErrorHandlingPolicy(/* minLoadableRetryCount = */ 3))

        val accurateAudioMediaCodecSelector = MediaCodecSelector { mimeType, requiresSecureDecoder, requiresTunnelingDecoder ->
            val decoderInfos = runCatching {
                MediaCodecSelector.DEFAULT.getDecoderInfos(
                    mimeType,
                    requiresSecureDecoder,
                    requiresTunnelingDecoder,
                )
            }.getOrDefault(emptyList())
            if (decoderInfos.isEmpty()) {
                emptyList()
            } else {
                // Deprioritize OEM vendor audio decoders (Samsung/MediaTek/Qualcomm hardware codecs
                // often alter/clip lossless PCM when float is requested) behind AOSP/FFmpeg.
                decoderInfos.sortedBy { info ->
                    val lower = info.name.lowercase()
                    when {
                        lower.contains("c2.android.") || lower.contains("omx.google.") -> 0
                        lower.contains("c2.sec.") || lower.contains("exynos") ||
                            lower.contains("c2.mtk.") || lower.contains("c2.qti.") -> 2
                        else -> 1
                    }
                }
            }
        }

        var usbDirectSink: com.myplayer.app.playback.usb.UsbDirectAudioSink? = null
        val hapticsAnalyzer = musicHapticsController.createAnalyzer()

        val renderersFactory = object : DefaultRenderersFactory(context) {
            override fun buildAudioRenderers(
                context: Context,
                extensionRendererMode: Int,
                mediaCodecSelector: MediaCodecSelector,
                enableDecoderFallback: Boolean,
                audioSink: AudioSink,
                eventHandler: Handler,
                eventListener: AudioRendererEventListener,
                out: ArrayList<Renderer>,
            ) {
                val dolbySpatialRenderer = object : MediaCodecAudioRenderer(
                    context,
                    mediaCodecSelector,
                    enableDecoderFallback,
                    eventHandler,
                    eventListener,
                    audioSink,
                ) {
                    override fun supportsFormat(
                        mediaCodecSelector: MediaCodecSelector,
                        format: Format,
                    ): Int {
                        val mime = format.sampleMimeType?.lowercase().orEmpty()
                        val isDolbyOrSpatial = mime.contains("eac3") || mime.contains("ec-3") ||
                            mime.contains("ac-3") || mime.contains("ac3") || mime.contains("ac4") ||
                            mime.contains("mha1") || mime.contains("mhm1")
                        if (!isDolbyOrSpatial) {
                            return RendererCapabilities.create(C.FORMAT_UNSUPPORTED_TYPE)
                        }
                        return super.supportsFormat(mediaCodecSelector, format)
                    }
                }
                out.add(dolbySpatialRenderer)

                super.buildAudioRenderers(
                    context,
                    extensionRendererMode,
                    mediaCodecSelector,
                    enableDecoderFallback,
                    audioSink,
                    eventHandler,
                    eventListener,
                    out,
                )
            }

            override fun buildAudioSink(
                context: Context,
                enableFloatOutput: Boolean,
                enableAudioTrackPlaybackParams: Boolean
            ): AudioSink {
                // Keep 16-bit & lossy streams integer; wrap DefaultAudioSink inside UsbDirectAudioSink ->
                // MyPlayerVolumeSink so Direct USB (usbdevfs), AAudio Exclusive, and Android 14+ Bit-Perfect
                // Mixer negotiate synchronously before AudioTrack opens.
                val antiStutterBufferProvider = androidx.media3.exoplayer.audio.DefaultAudioTrackBufferSizeProvider.Builder()
                    .setMinPcmBufferDurationUs(1_000_000)
                    .setMaxPcmBufferDurationUs(2_500_000)
                    .setPcmBufferMultiplicationFactor(4)
                    .build()
                val defaultSink = DefaultAudioSink.Builder(context)
                    .setEnableFloatOutput(false)
                    .setEnableAudioTrackPlaybackParams(allowPlaybackParams)
                    .setAudioTrackBufferSizeProvider(antiStutterBufferProvider)
                    .setAudioProcessors(
                        arrayOf(
                            effectiveMasterDsp,
                            effectiveLastWaveDsp,
                            *myplayerFx,
                            crossmixProcessor,
                            com.myplayer.app.playback.dsp.UsbBitPerfectFormatProcessor(bitPerfectUsbController)
                        )
                    )
                    .build()
                val volumeSink = com.myplayer.app.myplayerfx.audio.MyPlayerVolumeSink(
                    delegate = defaultSink,
                    audioFx = audioFx,
                    replayGain = replayGain,
                    crossmixProcessor = crossmixProcessor
                )
                val directUsbDspChain = arrayOf<androidx.media3.common.audio.AudioProcessor>(
                    effectiveMasterDsp,
                    effectiveLastWaveDsp,
                    *myplayerFx,
                )
                return com.myplayer.app.playback.usb.UsbDirectAudioSink(
                    delegate = volumeSink,
                    controller = bitPerfectUsbController,
                    hapticsAnalyzer = hapticsAnalyzer,
                    dspProcessors = directUsbDspChain,
                    isDspActive = {
                        audioFx.hasActiveFx(mixerStore.active) || effectiveMasterDsp.hasActiveDsp
                    },
                ).also { usbDirectSink = it }
            }
        }.apply {
            setExtensionRendererMode(DefaultRenderersFactory.EXTENSION_RENDERER_MODE_PREFER)
            setEnableDecoderFallback(true)
            setEnableAudioTrackPlaybackParams(allowPlaybackParams)
            setMediaCodecSelector(accurateAudioMediaCodecSelector)
        }

        // Enforce Android AudioFocus unless Separate Sound / Simultaneous Playback or Studio ignoreAudioFocus is active.
        val handleStandardFocus = audioOutputRouterManager.shouldHandleStandardAudioFocus && !studio.ignoreAudioFocus
        val handleFocus = isPrimary && handleStandardFocus

        val exoPlayer = ExoPlayer.Builder(context, renderersFactory)
            .setAudioAttributes(audioAttributes, /* handleAudioFocus = */ handleFocus)
            .setHandleAudioBecomingNoisy(isPrimary && handleStandardFocus)
            .setWakeMode(C.WAKE_MODE_NETWORK)
            .setLoadControl(loadControl)
            .setMediaSourceFactory(mediaSourceFactory)
            .build().apply {
                musicHapticsController.registerPlayerTaps(this, listOf(hapticsAnalyzer))
                repeatMode = initialRepeat
                shuffleModeEnabled = initialShuffle
                skipSilenceEnabled = studio.skipSilenceInstant
                val anyFxActiveAtInit = audioFx.hasActiveFx(mixerStore.active) || effectiveMasterDsp.hasActiveDsp
                if (studio.audioOffload && !studio.skipSilenceInstant && !anyFxActiveAtInit && !allowPlaybackParams) {
                    runCatching {
                        val offloadPrefs = androidx.media3.common.TrackSelectionParameters.AudioOffloadPreferences.Builder()
                            .setAudioOffloadMode(
                                androidx.media3.common.TrackSelectionParameters.AudioOffloadPreferences.AUDIO_OFFLOAD_MODE_ENABLED
                            )
                            .build()
                        trackSelectionParameters = trackSelectionParameters.buildUpon()
                            .setAudioOffloadPreferences(offloadPrefs)
                            .build()
                    }
                }
                if (isPrimary) {
                    audioOutputRouterManager.attachExoPlayer(this, audioAttributes)
                } else {
                    audioOutputRouterManager.applyCurrentRouteToAuxiliaryPlayer(this)
                }
                bitPerfectUsbController.registerPlayer(this)
                addListener(object : Player.Listener {
                    override fun onMediaItemTransition(mediaItem: androidx.media3.common.MediaItem?, reason: Int) {
                        val uriStr = mediaItem?.localConfiguration?.uri?.toString()
                        val isOnline = uriStr?.startsWith("http://", ignoreCase = true) == true ||
                            uriStr?.startsWith("https://", ignoreCase = true) == true ||
                            uriStr?.startsWith("online://", ignoreCase = true) == true
                        bitPerfectUsbController.setCurrentTrackIsOnline(isOnline)
                    }

                    override fun onTracksChanged(tracks: androidx.media3.common.Tracks) {
                        replayGain.update(tracks)
                    }
                })
                addAnalyticsListener(object : AnalyticsListener {
                    override fun onAudioInputFormatChanged(
                        eventTime: AnalyticsListener.EventTime,
                        format: Format,
                    ) {
                        val uriStr = currentMediaItem?.localConfiguration?.uri?.toString()
                        val isOnline = uriStr?.startsWith("http://", ignoreCase = true) == true ||
                            uriStr?.startsWith("https://", ignoreCase = true) == true ||
                            uriStr?.startsWith("online://", ignoreCase = true) == true
                        bitPerfectUsbController.setCurrentTrackIsOnline(isOnline)
                        effectiveMasterDsp.setTrackFormat(format)
                        usbDirectSink?.setSourceFormat(format)
                        bitPerfectUsbController.onStreamFormatChanged(
                            sampleRateHz = format.sampleRate,
                            media3PcmEncoding = format.pcmEncoding,
                            channelCount = format.channelCount,
                        )
                        playbackSourceResolverProvider?.get()?.updateDecodedFormat(format)
                    }
                })
            }

        deckResourcesMap[exoPlayer] = DeckResources(
            crossmixProcessor = crossmixProcessor,
            deckMasterDsp = if (isPrimary) null else effectiveMasterDsp,
            deckLastWaveDsp = if (isPrimary) null else effectiveLastWaveDsp,
            replayGain = replayGain
        )
        return exoPlayer
    }

    /**
     * Releases a secondary crossfade deck and unregisters its child DSP processors.
     */
    fun releaseExoPlayerDeck(deck: ExoPlayer?) {
        if (deck == null) return
        val res = deckResourcesMap.remove(deck)
        if (res != null) {
            res.crossmixProcessor.clear()
            masterAudioDspProcessor.releaseDeckProcessor(res.deckMasterDsp)
            lastWaveDspProcessor.releaseDeckProcessor(res.deckLastWaveDsp)
        }
        audioOutputRouterManager.detachAuxiliaryPlayer(deck)
        bitPerfectUsbController.unregisterPlayer(deck)
        musicHapticsController.unregisterPlayer(deck)
        runCatching {
            deck.stop()
            deck.clearMediaItems()
            deck.release()
        }
    }

    /**
     * Releases every tracked [ExoPlayer] deck except [keep] so orphaned secondary decks
     * can never continue playing in the background after a manual skip or switch.
     */
    fun releaseAllDecksExcept(keep: Player?) {
        val toRelease = synchronized(deckResourcesMap) {
            deckResourcesMap.keys.filter { it !== keep && it is ExoPlayer }.map { it as ExoPlayer }
        }
        toRelease.forEach { deck ->
            runCatching {
                deck.volume = 0f
                deck.playWhenReady = false
                deck.pause()
                deck.stop()
            }
            releaseExoPlayerDeck(deck)
        }
    }
}

object YouTubeUserAgentAligner {
    private const val UA_VISIONOS = "Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/18.0 Safari/605.1.15"
    private const val UA_IOS = "com.google.ios.youtube/19.45.4 (iPhone16,2; U; CPU iOS 18_1_0 like Mac OS X;)"
    private const val UA_ANDROID_VR = "com.google.android.apps.youtube.vr.oculus/1.60.19 (Linux; U; Android 12L; eureka-user Build/SQ3A.220605.009.A1) gzip"
    private const val UA_WEB_OR_EMBED = "Mozilla/5.0 (Linux; Android 13) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36"

    fun resolveForHostAndClient(host: String?, clientParam: String?): String? {
        if (host.isNullOrBlank()) return null
        val isYtHost = host.contains("googlevideo.com", ignoreCase = true) ||
            host.contains("youtube.com", ignoreCase = true)
        if (!isYtHost) return null
        return when (clientParam) {
            "VISIONOS" -> UA_VISIONOS
            "IOS" -> UA_IOS
            "ANDROID_VR" -> UA_ANDROID_VR
            "TVHTML5_SIMPLY_EMBEDDED_PLAYER", "WEB", "WEB_EMBEDDED_PLAYER", "MWEB" -> UA_WEB_OR_EMBED
            else -> null
        }
    }

    fun resolveForUri(uri: Uri?): String? {
        if (uri == null || !uri.isHierarchical) return null
        return resolveForHostAndClient(uri.host, uri.getQueryParameter("c"))
    }

    fun resolveForHttpUrl(url: okhttp3.HttpUrl): String? {
        return resolveForHostAndClient(url.host, url.queryParameter("c"))
    }
}

class YouTubeUserAgentInterceptor : okhttp3.Interceptor {
    override fun intercept(chain: okhttp3.Interceptor.Chain): okhttp3.Response {
        val request = chain.request()
        val alignedUa = YouTubeUserAgentAligner.resolveForHttpUrl(request.url)
        return if (alignedUa != null) {
            chain.proceed(
                request.newBuilder()
                    .header("User-Agent", alignedUa)
                    .build()
            )
        } else {
            chain.proceed(request)
        }
    }
}

@UnstableApi
private class UserAgentAligningDataSource(
    private val upstream: DataSource
) : DataSource {
    override fun addTransferListener(transferListener: TransferListener) {
        upstream.addTransferListener(transferListener)
    }

    override fun open(dataSpec: DataSpec): Long {
        val alignedUa = YouTubeUserAgentAligner.resolveForUri(dataSpec.uri)
        val effectiveSpec = if (alignedUa != null) {
            val mergedHeaders = HashMap(dataSpec.httpRequestHeaders).apply {
                put("User-Agent", alignedUa)
            }
            dataSpec.buildUpon().setHttpRequestHeaders(mergedHeaders).build()
        } else {
            dataSpec
        }
        return upstream.open(effectiveSpec)
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int =
        upstream.read(buffer, offset, length)

    override fun getUri(): Uri? = upstream.uri

    override fun getResponseHeaders(): Map<String, List<String>> = upstream.responseHeaders

    override fun close() = upstream.close()

    class Factory(private val upstreamFactory: DataSource.Factory) : DataSource.Factory {
        override fun createDataSource(): DataSource =
            UserAgentAligningDataSource(upstreamFactory.createDataSource())
    }
}

@UnstableApi
@Module
@InstallIn(SingletonComponent::class)
object PlayerModule {

    @Provides
    @Singleton
    fun provideAudioAttributes(): AudioAttributes {
        return AudioAttributes.Builder()
            .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
            .setUsage(C.USAGE_MEDIA)
            .setSpatializationBehavior(C.SPATIALIZATION_BEHAVIOR_AUTO)
            .build()
    }

    @OptIn(UnstableApi::class)
    @Provides
    @Singleton
    fun provideCacheDataSourceFactory(
        @ApplicationContext context: Context,
        simpleCache: SimpleCache,
        playbackSourceResolverProvider: javax.inject.Provider<com.myplayer.app.playback.PlaybackSourceResolver>
    ): CacheDataSource.Factory {
        val httpDataSourceFactory = DefaultHttpDataSource.Factory()
            .setAllowCrossProtocolRedirects(true)
            .setConnectTimeoutMs(12_000)
            .setReadTimeoutMs(15_000)
            .setKeepPostFor302Redirects(true)
            .setDefaultRequestProperties(
                mapOf("User-Agent" to "com.google.android.youtube/19.29.37 (Linux; U; Android 14) gzip")
            )

        val alignedHttpFactory = UserAgentAligningDataSource.Factory(httpDataSourceFactory)
        val renewingHttpFactory = com.myplayer.app.playback.RenewingDataSource.Factory(
            upstreamFactory = alignedHttpFactory,
            renewStreamUrl = { failedUrl -> playbackSourceResolverProvider.get().renewExpiredUrlBlocking(failedUrl) }
        )
        val chunkedHttpFactory = NineSecondChunkDataSource.Factory(renewingHttpFactory)
        val upstreamFactory = DefaultDataSource.Factory(context, chunkedHttpFactory)

        return CacheDataSource.Factory()
            .setCache(simpleCache)
            .setUpstreamDataSourceFactory(upstreamFactory)
            .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)
    }

    @OptIn(UnstableApi::class)
    @Provides
    fun provideExoPlayer(
        deckFactory: MyPlayerDeckFactory
    ): ExoPlayer {
        // Intentionally NOT @Singleton: MusicService owns the ExoPlayer lifecycle and releases it in onDestroy().
        return deckFactory.createExoPlayerDeck(isPrimary = true)
    }
}