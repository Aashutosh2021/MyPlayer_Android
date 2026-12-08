package com.myplayer.app.stems.engine

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.util.Log
import com.myplayer.app.stems.model.SeparatedStemTrack
import com.myplayer.app.stems.model.StemMixPreset
import com.myplayer.app.stems.model.StemMixState
import com.myplayer.app.stems.model.StemType
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.atomic.AtomicLong
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.tanh

/**
 * Sample-accurate, zero-drift 4-stem synchronized playback mixer.
 *
 * Reads all 4 separated stereo PCM-16 WAV files in lock-step on a single [AudioTrack] clock so
 * Vocals, Drums, Bass, and Background/Music stay 100% phase-locked across play, pause, and seek.
 * Applies 5 ms zipper-free gain smoothing and soft-knee peak protection.
 */
@Singleton
class StemPlaybackMixer @Inject constructor() {

    companion object {
        private const val TAG = "StemPlaybackMixer"
        private const val WAV_HEADER_BYTES = 44L
        private const val BYTES_PER_FRAME = 4 // Stereo 16-bit PCM
        private const val BLOCK_FRAMES = 1024
        private const val SOFT_KNEE = 0.85f
        private const val CEILING = 0.96f
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _activeTrack = MutableStateFlow<SeparatedStemTrack?>(null)
    val activeTrack: StateFlow<SeparatedStemTrack?> = _activeTrack.asStateFlow()

    private val _mixState = MutableStateFlow(StemMixState())
    val mixState: StateFlow<StemMixState> = _mixState.asStateFlow()

    private val _isPlaying = MutableStateFlow(false)
    val isPlaying: StateFlow<Boolean> = _isPlaying.asStateFlow()

    private val _positionMs = MutableStateFlow(0L)
    val positionMs: StateFlow<Long> = _positionMs.asStateFlow()

    private val _durationMs = MutableStateFlow(0L)
    val durationMs: StateFlow<Long> = _durationMs.asStateFlow()

    @Volatile private var targetGainVocals = 1f
    @Volatile private var targetGainDrums = 1f
    @Volatile private var targetGainBass = 1f
    @Volatile private var targetGainOther = 1f

    private val pendingSeekFrame = AtomicLong(-1L)
    @Volatile private var currentFrame = 0L
    @Volatile private var totalFrames = 0L
    @Volatile private var sampleRateHz = 44100

    private var playbackJob: Job? = null
    @Volatile private var audioTrack: AudioTrack? = null

    fun loadTrack(track: SeparatedStemTrack, autoPlay: Boolean = true) {
        stop()
        if (!track.allFilesExist()) {
            Log.w(TAG, "Cannot load track ${track.trackId}: stem files missing")
            return
        }
        _activeTrack.value = track
        sampleRateHz = track.sampleRateHz.coerceAtLeast(8000)
        val firstFile = track.stemFiles[StemType.VOCALS] ?: return
        val dataBytes = (firstFile.length() - WAV_HEADER_BYTES).coerceAtLeast(0L)
        totalFrames = dataBytes / BYTES_PER_FRAME
        currentFrame = 0L
        _durationMs.value = if (track.durationMs > 0L) track.durationMs else (totalFrames * 1000L / sampleRateHz)
        _positionMs.value = 0L
        syncTargetGains(_mixState.value)
        if (autoPlay) play()
    }

    fun play() {
        val track = _activeTrack.value ?: return
        if (_isPlaying.value && playbackJob?.isActive == true) return
        if (currentFrame >= totalFrames && totalFrames > 0L) {
            currentFrame = 0L
            _positionMs.value = 0L
        }
        _isPlaying.value = true
        startAudioLoop(track)
    }

    fun pause() {
        _isPlaying.value = false
        playbackJob?.cancel()
        playbackJob = null
        releaseAudioTrack()
    }

    fun togglePlayPause() {
        if (_isPlaying.value) pause() else play()
    }

    fun seekTo(positionMs: Long) {
        val clampedMs = positionMs.coerceIn(0L, _durationMs.value.coerceAtLeast(0L))
        val targetFrame = (clampedMs * sampleRateHz / 1000L).coerceIn(0L, totalFrames)
        currentFrame = targetFrame
        pendingSeekFrame.set(targetFrame)
        _positionMs.value = clampedMs
    }

    fun setStemGain(type: StemType, gain: Float) {
        val clamped = gain.coerceIn(0f, 1.5f)
        val current = _mixState.value
        val next = current.copy(
            gains = current.gains + (type to clamped),
            muted = if (clamped > 0.01f) current.muted - type else current.muted,
            activePreset = null
        )
        _mixState.value = next
        syncTargetGains(next)
    }

    fun toggleMute(type: StemType) {
        val current = _mixState.value
        val nextMuted = if (type in current.muted) current.muted - type else current.muted + type
        val next = current.copy(muted = nextMuted, activePreset = null)
        _mixState.value = next
        syncTargetGains(next)
    }

    fun toggleSolo(type: StemType) {
        val current = _mixState.value
        val nextSoloed = if (type in current.soloed) current.soloed - type else current.soloed + type
        val next = current.copy(soloed = nextSoloed, activePreset = null)
        _mixState.value = next
        syncTargetGains(next)
    }

    fun applyPreset(preset: StemMixPreset) {
        val next = StemMixState.forPreset(preset)
        _mixState.value = next
        syncTargetGains(next)
    }

    fun stop() {
        _isPlaying.value = false
        playbackJob?.cancel()
        playbackJob = null
        releaseAudioTrack()
        currentFrame = 0L
        _positionMs.value = 0L
    }

    private fun syncTargetGains(state: StemMixState) {
        targetGainVocals = state.effectiveGain(StemType.VOCALS)
        targetGainDrums = state.effectiveGain(StemType.DRUMS)
        targetGainBass = state.effectiveGain(StemType.BASS)
        targetGainOther = state.effectiveGain(StemType.OTHER)
    }

    private fun startAudioLoop(track: SeparatedStemTrack) {
        playbackJob?.cancel()
        playbackJob = scope.launch {
            val rafs = HashMap<StemType, RandomAccessFile>(4)
            var localTrack: AudioTrack? = null
            try {
                for (stem in StemType.ORDERED) {
                    val f = track.stemFiles[stem] ?: continue
                    rafs[stem] = RandomAccessFile(f, "r")
                }

                val minBuf = AudioTrack.getMinBufferSize(
                    sampleRateHz,
                    AudioFormat.CHANNEL_OUT_STEREO,
                    AudioFormat.ENCODING_PCM_16BIT
                ).coerceAtLeast(BLOCK_FRAMES * BYTES_PER_FRAME * 2)

                val at = AudioTrack.Builder()
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_MEDIA)
                            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                            .build()
                    )
                    .setAudioFormat(
                        AudioFormat.Builder()
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setSampleRate(sampleRateHz)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO)
                            .build()
                    )
                    .setBufferSizeInBytes(minBuf)
                    .setTransferMode(AudioTrack.MODE_STREAM)
                    .build()
                localTrack = at
                audioTrack = at
                at.play()

                seekAllFiles(rafs, currentFrame)

                val blockBytes = BLOCK_FRAMES * BYTES_PER_FRAME
                val rawV = ByteArray(blockBytes)
                val rawD = ByteArray(blockBytes)
                val rawB = ByteArray(blockBytes)
                val rawO = ByteArray(blockBytes)
                val mixOut = ByteArray(blockBytes)
                val outBuf = ByteBuffer.wrap(mixOut).order(ByteOrder.LITTLE_ENDIAN)

                var gV = targetGainVocals
                var gD = targetGainDrums
                var gB = targetGainBass
                var gO = targetGainOther
                val smoothAlpha = 1f / (sampleRateHz * 0.005f).coerceAtLeast(1f)
                val invScale = 1f / 32768f

                while (isActive && _isPlaying.value) {
                    val seekTarget = pendingSeekFrame.getAndSet(-1L)
                    if (seekTarget >= 0L) {
                        currentFrame = seekTarget
                        seekAllFiles(rafs, currentFrame)
                    }

                    val rV = readFullyOrEof(rafs[StemType.VOCALS], rawV)
                    val rD = readFullyOrEof(rafs[StemType.DRUMS], rawD)
                    val rB = readFullyOrEof(rafs[StemType.BASS], rawB)
                    val rO = readFullyOrEof(rafs[StemType.OTHER], rawO)
                    val minBytes = minOf(rV, rD, rB, rO)
                    val framesRead = minBytes / BYTES_PER_FRAME
                    if (framesRead <= 0) {
                        // Track finished cleanly
                        currentFrame = 0L
                        _positionMs.value = 0L
                        _isPlaying.value = false
                        break
                    }

                    val sbV = ByteBuffer.wrap(rawV, 0, framesRead * BYTES_PER_FRAME).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
                    val sbD = ByteBuffer.wrap(rawD, 0, framesRead * BYTES_PER_FRAME).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
                    val sbB = ByteBuffer.wrap(rawB, 0, framesRead * BYTES_PER_FRAME).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
                    val sbO = ByteBuffer.wrap(rawO, 0, framesRead * BYTES_PER_FRAME).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()

                    val tV = targetGainVocals
                    val tD = targetGainDrums
                    val tB = targetGainBass
                    val tO = targetGainOther

                    outBuf.clear()
                    for (f in 0 until framesRead) {
                        gV += (tV - gV) * smoothAlpha
                        gD += (tD - gD) * smoothAlpha
                        gB += (tB - gB) * smoothAlpha
                        gO += (tO - gO) * smoothAlpha

                        val idxL = f * 2
                        val idxR = idxL + 1
                        val sumL = (sbV.get(idxL) * gV + sbD.get(idxL) * gD + sbB.get(idxL) * gB + sbO.get(idxL) * gO) * invScale
                        val sumR = (sbV.get(idxR) * gV + sbD.get(idxR) * gD + sbB.get(idxR) * gB + sbO.get(idxR) * gO) * invScale

                        outBuf.putShort((softLimit(sumL) * 32767f).roundToInt().coerceIn(-32768, 32767).toShort())
                        outBuf.putShort((softLimit(sumR) * 32767f).roundToInt().coerceIn(-32768, 32767).toShort())
                    }

                    at.write(mixOut, 0, framesRead * BYTES_PER_FRAME)
                    currentFrame += framesRead
                    _positionMs.value = (currentFrame * 1000L) / sampleRateHz
                }
            } catch (e: Exception) {
                Log.e(TAG, "StemPlaybackMixer error", e)
            } finally {
                rafs.values.forEach { runCatching { it.close() } }
                releaseSpecificTrack(localTrack)
                if (audioTrack === localTrack) audioTrack = null
            }
        }
    }

    private fun seekAllFiles(rafs: Map<StemType, RandomAccessFile>, frame: Long) {
        val bytePos = WAV_HEADER_BYTES + (frame.coerceAtLeast(0L) * BYTES_PER_FRAME)
        for (raf in rafs.values) {
            runCatching { raf.seek(bytePos.coerceAtMost(raf.length())) }
        }
    }

    private fun readFullyOrEof(raf: RandomAccessFile?, dest: ByteArray): Int {
        if (raf == null) return 0
        var total = 0
        while (total < dest.size) {
            val r = raf.read(dest, total, dest.size - total)
            if (r <= 0) break
            total += r
        }
        return total
    }

    private fun softLimit(x: Float): Float {
        if (!x.isFinite()) return 0f
        val a = abs(x)
        if (a <= SOFT_KNEE) return x
        val range = CEILING - SOFT_KNEE
        val s = SOFT_KNEE + range * tanh(((a - SOFT_KNEE) / range).toDouble()).toFloat()
        return if (x >= 0f) s else -s
    }

    private fun releaseAudioTrack() {
        val at = audioTrack
        audioTrack = null
        releaseSpecificTrack(at)
    }

    private fun releaseSpecificTrack(at: AudioTrack?) {
        if (at != null) {
            runCatching { at.pause() }
            runCatching { at.flush() }
            runCatching { at.stop() }
            runCatching { at.release() }
        }
    }
}
