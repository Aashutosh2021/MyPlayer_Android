package com.myplayer.app.stems.data

import android.content.Context
import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import android.os.Build
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.BufferedOutputStream
import java.io.Closeable
import java.io.File
import java.io.FileOutputStream
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.coroutines.coroutineContext
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Decodes local audio files, SAF `content://` URIs, or HTTP streams into 44.1 kHz Stereo Float32 PCM
 * using Android's [MediaCodec], and writes separated stems as standard 16-bit PCM stereo WAV files.
 *
 * Designed with a disk-backed streaming pipeline (`< 2 MB` peak Java heap) so long tracks never
 * allocate multi-hundred-MB arrays on Android's managed heap.
 */
object StemAudioDecoder {

    private const val SQRT_HALF = 0.70710677f
    private const val MAX_IDLE_DECODE_SPINS = 2_500 // ~25s stall guard at 10ms dequeue timeout

    data class DecodedStereoPcm(
        val interleaved: FloatArray,
        val sampleRateHz: Int,
        val durationMs: Long
    ) {
        val frameCount: Int get() = interleaved.size / 2
    }

    /**
     * Disk-backed little-endian interleaved stereo `Float32` (`[L, R]` = 8 bytes/frame) temporary file.
     */
    data class DecodedPcmFile(
        val file: File,
        val frameCount: Long,
        val sampleRateHz: Int,
        val durationMs: Long
    ) : Closeable {
        override fun close() {
            runCatching { if (file.exists()) file.delete() }
        }
    }

    /**
     * Streams decoded + anti-aliased resampled 44.1 kHz stereo `Float32` PCM directly to a temporary
     * disk file under `cacheDir/stems_tmp/`, keeping peak Java heap usage under ~2 MB for any track length.
     */
    suspend fun decodeToStereoPcmFile(
        context: Context,
        sourcePathOrUri: String,
        targetSampleRateHz: Int = 44100,
        onProgress: (Float) -> Unit = {}
    ): DecodedPcmFile = withContext(Dispatchers.IO) {
        val tmpDir = File(context.cacheDir, "stems_tmp").apply { mkdirs() }
        val tmpFile = File(tmpDir, "decoded_${System.nanoTime()}.pcm")
        val extractor = MediaExtractor()
        var codec: MediaCodec? = null
        var succeeded = false

        try {
            when {
                sourcePathOrUri.startsWith("content://") -> {
                    extractor.setDataSource(context, Uri.parse(sourcePathOrUri), null)
                }
                sourcePathOrUri.startsWith("http://") || sourcePathOrUri.startsWith("https://") -> {
                    extractor.setDataSource(sourcePathOrUri, emptyMap())
                }
                sourcePathOrUri.startsWith("file://") -> {
                    extractor.setDataSource(Uri.parse(sourcePathOrUri).path ?: sourcePathOrUri)
                }
                else -> {
                    extractor.setDataSource(sourcePathOrUri)
                }
            }

            var audioTrackIndex = -1
            var audioFormat: MediaFormat? = null
            for (i in 0 until extractor.trackCount) {
                val fmt = extractor.getTrackFormat(i)
                val mime = fmt.getString(MediaFormat.KEY_MIME) ?: continue
                if (mime.startsWith("audio/")) {
                    audioTrackIndex = i
                    audioFormat = fmt
                    break
                }
            }
            if (audioTrackIndex < 0 || audioFormat == null) {
                throw IllegalArgumentException("No audio track found in selected file")
            }

            extractor.selectTrack(audioTrackIndex)
            val mime = audioFormat.getString(MediaFormat.KEY_MIME)
                ?: throw IllegalArgumentException("Missing audio MIME format")
            var srcSampleRate = if (audioFormat.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                audioFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE).coerceIn(8000, 384000)
            } else {
                targetSampleRateHz
            }
            var srcChannels = if (audioFormat.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                audioFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceIn(1, 8)
            } else {
                2
            }
            var pcmEncoding = readPcmEncoding(audioFormat)
            val durationUs = if (audioFormat.containsKey(MediaFormat.KEY_DURATION)) {
                audioFormat.getLong(MediaFormat.KEY_DURATION).coerceAtLeast(0L)
            } else {
                0L
            }

            codec = MediaCodec.createDecoderByType(mime)
            codec.configure(audioFormat, null, null, 0)
            codec.start()

            var resampler = StreamingStereoResampler(srcSampleRate, targetSampleRateHz)
            var writtenFrames = 0L
            var decodeStereoBuf = FloatArray(8192 * 2)
            var resampleOutBuf = FloatArray(16384 * 2)
            val ioByteBuf = ByteBuffer.allocate(16384 * 8).order(ByteOrder.LITTLE_ENDIAN)

            BufferedOutputStream(FileOutputStream(tmpFile), 64 * 1024).use { bos ->
                fun writeStereoFloats(interleaved: FloatArray, frames: Int) {
                    var offsetFrames = 0
                    while (offsetFrames < frames) {
                        val batch = minOf(16384, frames - offsetFrames)
                        ioByteBuf.clear()
                        val fb = ioByteBuf.asFloatBuffer()
                        fb.put(interleaved, offsetFrames * 2, batch * 2)
                        bos.write(ioByteBuf.array(), 0, batch * 8)
                        offsetFrames += batch
                        writtenFrames += batch
                    }
                }

                val bufferInfo = MediaCodec.BufferInfo()
                var inputDone = false
                var outputDone = false
                var idleSpins = 0

                while (!outputDone) {
                    coroutineContext.ensureActive()
                    var progressed = false

                    if (!inputDone) {
                        val inIdx = codec.dequeueInputBuffer(10_000L)
                        if (inIdx >= 0) {
                            progressed = true
                            val inBuf = codec.getInputBuffer(inIdx)
                            val sampleSize = if (inBuf != null) extractor.readSampleData(inBuf, 0) else -1
                            if (sampleSize < 0) {
                                codec.queueInputBuffer(inIdx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                                inputDone = true
                            } else {
                                val pts = extractor.sampleTime
                                codec.queueInputBuffer(inIdx, 0, sampleSize, pts, 0)
                                extractor.advance()
                                if (durationUs > 0L && pts > 0L) {
                                    onProgress((pts.toFloat() / durationUs.toFloat()).coerceIn(0f, 0.97f))
                                }
                            }
                        }
                    }

                    val outIdx = codec.dequeueOutputBuffer(bufferInfo, 10_000L)
                    when {
                        outIdx >= 0 -> {
                            progressed = true
                            val outBuf = codec.getOutputBuffer(outIdx)
                            if (outBuf != null && bufferInfo.size > 0) {
                                val safeOffset = bufferInfo.offset.coerceAtLeast(0)
                                val safeLimit = (safeOffset + bufferInfo.size).coerceAtMost(outBuf.capacity())
                                if (safeLimit > safeOffset) {
                                    outBuf.position(safeOffset)
                                    outBuf.limit(safeLimit)
                                    val neededFrames = estimateDecodedFrames(
                                        byteCount = safeLimit - safeOffset,
                                        channels = srcChannels,
                                        pcmEncoding = pcmEncoding
                                    )
                                    if (neededFrames > 0) {
                                        if (decodeStereoBuf.size < neededFrames * 2) {
                                            decodeStereoBuf = FloatArray(neededFrames * 2)
                                        }
                                        val decodedFrames = decodeBufferToStereoFloat(
                                            buf = outBuf,
                                            byteCount = safeLimit - safeOffset,
                                            srcChannels = srcChannels,
                                            pcmEncoding = pcmEncoding,
                                            outStereo = decodeStereoBuf
                                        )
                                        if (decodedFrames > 0) {
                                            val maxOut = resampler.estimateOutputFrames(decodedFrames) + 16
                                            if (resampleOutBuf.size < maxOut * 2) {
                                                resampleOutBuf = FloatArray(maxOut * 2)
                                            }
                                            val outFrames = resampler.process(
                                                srcInterleaved = decodeStereoBuf,
                                                srcFrames = decodedFrames,
                                                dstInterleaved = resampleOutBuf
                                            )
                                            if (outFrames > 0) {
                                                writeStereoFloats(resampleOutBuf, outFrames)
                                            }
                                        }
                                    }
                                }
                            }
                            codec.releaseOutputBuffer(outIdx, false)
                            if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                                outputDone = true
                            }
                        }
                        outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                            progressed = true
                            val newFmt = codec.outputFormat
                            val newRate = if (newFmt.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                                newFmt.getInteger(MediaFormat.KEY_SAMPLE_RATE).coerceIn(8000, 384000)
                            } else {
                                srcSampleRate
                            }
                            if (newFmt.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                                srcChannels = newFmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceIn(1, 8)
                            }
                            pcmEncoding = readPcmEncoding(newFmt, pcmEncoding)
                            if (newRate != srcSampleRate) {
                                val tail = resampler.flush(resampleOutBuf)
                                if (tail > 0) writeStereoFloats(resampleOutBuf, tail)
                                srcSampleRate = newRate
                                resampler = StreamingStereoResampler(srcSampleRate, targetSampleRateHz)
                            }
                        }
                    }

                    if (progressed) {
                        idleSpins = 0
                    } else {
                        idleSpins++
                        if (idleSpins > MAX_IDLE_DECODE_SPINS) {
                            throw IllegalStateException("Audio decoder stalled on source stream")
                        }
                    }
                }

                val tailFrames = resampler.flush(resampleOutBuf)
                if (tailFrames > 0) {
                    writeStereoFloats(resampleOutBuf, tailFrames)
                }
                bos.flush()
            }

            if (writtenFrames <= 0L) {
                throw IllegalArgumentException("Decoded audio contains 0 PCM frames")
            }

            onProgress(1f)
            succeeded = true
            val actualDurationMs = (writtenFrames * 1000L) / targetSampleRateHz
            DecodedPcmFile(
                file = tmpFile,
                frameCount = writtenFrames,
                sampleRateHz = targetSampleRateHz,
                durationMs = actualDurationMs
            )
        } finally {
            runCatching { codec?.stop() }
            runCatching { codec?.release() }
            runCatching { extractor.release() }
            if (!succeeded) {
                runCatching { if (tmpFile.exists()) tmpFile.delete() }
            }
        }
    }

    /**
     * Compatibility in-memory decode helper (uses [decodeToStereoPcmFile] under the hood).
     */
    suspend fun decodeToStereoFloat(
        context: Context,
        sourcePathOrUri: String,
        targetSampleRateHz: Int = 44100,
        onProgress: (Float) -> Unit = {}
    ): DecodedStereoPcm = withContext(Dispatchers.IO) {
        decodeToStereoPcmFile(context, sourcePathOrUri, targetSampleRateHz, onProgress).use { pcmFile ->
            val frames = pcmFile.frameCount.coerceAtMost(Int.MAX_VALUE / 4L).toInt()
            val out = FloatArray(frames * 2)
            RandomAccessFile(pcmFile.file, "r").use { raf ->
                val raw = ByteArray(8192 * 8)
                val bb = ByteBuffer.wrap(raw).order(ByteOrder.LITTLE_ENDIAN)
                var readFrames = 0
                while (readFrames < frames) {
                    val batch = minOf(8192, frames - readFrames)
                    raf.readFully(raw, 0, batch * 8)
                    bb.position(0)
                    bb.limit(batch * 8)
                    bb.asFloatBuffer().get(out, readFrames * 2, batch * 2)
                    readFrames += batch
                }
            }
            DecodedStereoPcm(
                interleaved = out,
                sampleRateHz = pcmFile.sampleRateHz,
                durationMs = pcmFile.durationMs
            )
        }
    }

    private fun readPcmEncoding(
        format: MediaFormat,
        fallback: Int = AudioFormat.ENCODING_PCM_16BIT
    ): Int {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N &&
            format.containsKey(MediaFormat.KEY_PCM_ENCODING)
        ) {
            format.getInteger(MediaFormat.KEY_PCM_ENCODING)
        } else {
            fallback
        }
    }

    private fun bytesPerSampleFor(pcmEncoding: Int): Int = when (pcmEncoding) {
        AudioFormat.ENCODING_PCM_8BIT -> 1
        AudioFormat.ENCODING_PCM_24BIT_PACKED -> 3
        AudioFormat.ENCODING_PCM_FLOAT, AudioFormat.ENCODING_PCM_32BIT -> 4
        else -> 2 // ENCODING_PCM_16BIT
    }

    private fun estimateDecodedFrames(byteCount: Int, channels: Int, pcmEncoding: Int): Int {
        val frameBytes = bytesPerSampleFor(pcmEncoding) * channels.coerceAtLeast(1)
        return if (frameBytes > 0) byteCount / frameBytes else 0
    }

    internal fun decodeBufferToStereoFloat(
        buf: ByteBuffer,
        byteCount: Int,
        srcChannels: Int,
        pcmEncoding: Int,
        outStereo: FloatArray
    ): Int {
        val ch = srcChannels.coerceIn(1, 8)
        val bps = bytesPerSampleFor(pcmEncoding)
        val frameCount = byteCount / (bps * ch)
        if (frameCount <= 0) return 0

        buf.order(ByteOrder.LITTLE_ENDIAN)
        val chScratch = FloatArray(ch)
        val basePos = buf.position()

        for (f in 0 until frameCount) {
            val frameByteOffset = basePos + f * bps * ch
            for (c in 0 until ch) {
                val p = frameByteOffset + c * bps
                val sample = when (pcmEncoding) {
                    AudioFormat.ENCODING_PCM_FLOAT -> {
                        val v = buf.getFloat(p)
                        if (v.isFinite()) v.coerceIn(-1.5f, 1.5f) else 0f
                    }
                    AudioFormat.ENCODING_PCM_24BIT_PACKED -> {
                        val b0 = buf.get(p).toInt() and 0xFF
                        val b1 = buf.get(p + 1).toInt() and 0xFF
                        val b2 = buf.get(p + 2).toInt() // sign-extended MSB
                        val s24 = (b2 shl 16) or (b1 shl 8) or b0
                        s24 / 8388608f
                    }
                    AudioFormat.ENCODING_PCM_32BIT -> {
                        buf.getInt(p) / 2147483648f
                    }
                    AudioFormat.ENCODING_PCM_8BIT -> {
                        ((buf.get(p).toInt() and 0xFF) - 128) / 128f
                    }
                    else -> {
                        buf.getShort(p) / 32768f
                    }
                }
                chScratch[c] = sample
            }
            downmixFrameToStereo(chScratch, ch, outStereo, f * 2)
        }
        return frameCount
    }

    /**
     * ITU-R BS.775 multi-channel to stereo downmix so mono & 5.1/7.1 surround tracks preserve
     * center-channel vocals and LFE bass instead of dropping channels > 2.
     */
    internal fun downmixFrameToStereo(
        channels: FloatArray,
        channelCount: Int,
        outStereo: FloatArray,
        outOffset: Int
    ) {
        when (channelCount) {
            1 -> {
                val m = channels[0]
                outStereo[outOffset] = m
                outStereo[outOffset + 1] = m
            }
            2 -> {
                outStereo[outOffset] = channels[0]
                outStereo[outOffset + 1] = channels[1]
            }
            3 -> {
                // FL, FR, FC
                val c = channels[2] * SQRT_HALF
                outStereo[outOffset] = (channels[0] + c) * SQRT_HALF
                outStereo[outOffset + 1] = (channels[1] + c) * SQRT_HALF
            }
            4 -> {
                // FL, FR, RL, RR
                outStereo[outOffset] = (channels[0] + channels[2] * SQRT_HALF) * SQRT_HALF
                outStereo[outOffset + 1] = (channels[1] + channels[3] * SQRT_HALF) * SQRT_HALF
            }
            5 -> {
                // FL, FR, FC, SL, SR
                val c = channels[2] * SQRT_HALF
                outStereo[outOffset] = (channels[0] + c + channels[3] * SQRT_HALF) * 0.58f
                outStereo[outOffset + 1] = (channels[1] + c + channels[4] * SQRT_HALF) * 0.58f
            }
            else -> {
                // 5.1 / 7.1: FL(0), FR(1), FC(2), LFE(3), SL(4), SR(5), [RL(6), RR(7)]
                val c = channels[2] * SQRT_HALF
                val lfe = channels[3] * 0.25f
                var sl = channels[4] * SQRT_HALF
                var sr = channels[5] * SQRT_HALF
                if (channelCount >= 8) {
                    sl += channels[6] * 0.5f
                    sr += channels[7] * 0.5f
                }
                outStereo[outOffset] = (channels[0] + c + lfe + sl) * 0.55f
                outStereo[outOffset + 1] = (channels[1] + c + lfe + sr) * 0.55f
            }
        }
    }

    /**
     * Stateful streaming stereo resampler with 2nd-order Butterworth anti-aliasing low-pass filter
     * (when downsampling, e.g. 48 kHz -> 44.1 kHz) and 4-point Hermite cubic interpolation.
     */
    internal class StreamingStereoResampler(
        private val srcRate: Int,
        private val dstRate: Int
    ) {
        private val passthrough = (srcRate == dstRate || srcRate <= 0 || dstRate <= 0)
        private val step = if (passthrough) 1.0 else srcRate.toDouble() / dstRate.toDouble()
        private val useAntiAliasLpf = !passthrough && dstRate < srcRate

        // 2nd-order Butterworth LPF at 0.45 * dstRate (direct-form II transposed)
        private val b0: Float
        private val b1: Float
        private val b2: Float
        private val a1: Float
        private val a2: Float
        private var z1L = 0f
        private var z2L = 0f
        private var z1R = 0f
        private var z2R = 0f

        // 4-point sliding history [h0, h1, h2, h3] for seamless Catmull-Rom cubic interpolation
        private val histL = FloatArray(4)
        private val histR = FloatArray(4)
        private var initialized = false
        private var fracPos = 0.0 // fractional position relative to hist[1] -> hist[2]

        init {
            if (useAntiAliasLpf) {
                val fc = (0.45 * dstRate.toDouble()) / srcRate.toDouble()
                val w0 = 2.0 * PI * fc.coerceIn(0.01, 0.49)
                val cosW0 = cos(w0)
                val sinW0 = sin(w0)
                val alpha = sinW0 / sqrt(2.0)
                val a0 = 1.0 + alpha
                b0 = ((1.0 - cosW0) * 0.5 / a0).toFloat()
                b1 = ((1.0 - cosW0) / a0).toFloat()
                b2 = b0
                a1 = ((-2.0 * cosW0) / a0).toFloat()
                a2 = ((1.0 - alpha) / a0).toFloat()
            } else {
                b0 = 1f; b1 = 0f; b2 = 0f; a1 = 0f; a2 = 0f
            }
        }

        fun estimateOutputFrames(srcFrames: Int): Int {
            if (passthrough) return srcFrames
            return ((srcFrames.toDouble() / step) + 4.0).toInt()
        }

        fun process(
            srcInterleaved: FloatArray,
            srcFrames: Int,
            dstInterleaved: FloatArray
        ): Int {
            if (srcFrames <= 0) return 0
            if (passthrough) {
                System.arraycopy(srcInterleaved, 0, dstInterleaved, 0, srcFrames * 2)
                return srcFrames
            }

            var outFrames = 0
            for (i in 0 until srcFrames) {
                var sL = srcInterleaved[i * 2]
                var sR = srcInterleaved[i * 2 + 1]
                if (useAntiAliasLpf) {
                    val yL = b0 * sL + z1L
                    z1L = b1 * sL - a1 * yL + z2L
                    z2L = b2 * sL - a2 * yL
                    sL = yL

                    val yR = b0 * sR + z1R
                    z1R = b1 * sR - a1 * yR + z2R
                    z2R = b2 * sR - a2 * yR
                    sR = yR
                }

                if (!initialized) {
                    histL[0] = sL; histL[1] = sL; histL[2] = sL; histL[3] = sL
                    histR[0] = sR; histR[1] = sR; histR[2] = sR; histR[3] = sR
                    initialized = true
                    fracPos = 0.0
                    continue
                }

                histL[0] = histL[1]; histL[1] = histL[2]; histL[2] = histL[3]; histL[3] = sL
                histR[0] = histR[1]; histR[1] = histR[2]; histR[2] = histR[3]; histR[3] = sR

                while (fracPos < 1.0) {
                    val t = fracPos.toFloat()
                    dstInterleaved[outFrames * 2] = hermite4(histL[0], histL[1], histL[2], histL[3], t)
                    dstInterleaved[outFrames * 2 + 1] = hermite4(histR[0], histR[1], histR[2], histR[3], t)
                    outFrames++
                    fracPos += step
                }
                fracPos -= 1.0
            }
            return outFrames
        }

        fun flush(dstInterleaved: FloatArray): Int {
            if (passthrough || !initialized) return 0
            // Push 1 final duplicate sample so the 1-sample lookahead latency in hist[2]->hist[3] drains
            val tailIn = floatArrayOf(histL[3], histR[3])
            val count = process(tailIn, 1, dstInterleaved)
            initialized = false
            return count
        }

        private fun hermite4(y0: Float, y1: Float, y2: Float, y3: Float, t: Float): Float {
            val c0 = y1
            val c1 = 0.5f * (y2 - y0)
            val c2 = y0 - 2.5f * y1 + 2f * y2 - 0.5f * y3
            val c3 = 0.5f * (y3 - y0) + 1.5f * (y1 - y2)
            return ((c3 * t + c2) * t + c1) * t + c0
        }
    }

    /**
     * Streaming 16-bit PCM Stereo RIFF WAV writer with atomic `.tmp` commit and exact header size patching.
     */
    class WavStreamWriter(
        private val targetFile: File,
        private val sampleRateHz: Int,
        expectedTotalFrames: Long
    ) : Closeable {
        private val tmpFile = File(targetFile.parentFile, "${targetFile.name}.tmp")
        private val bos: BufferedOutputStream
        private val blockByteBuf = ByteBuffer.allocate(4096 * 4).order(ByteOrder.LITTLE_ENDIAN)
        private var writtenFrames = 0L
        private var closed = false

        init {
            targetFile.parentFile?.mkdirs()
            if (tmpFile.exists()) tmpFile.delete()
            bos = BufferedOutputStream(FileOutputStream(tmpFile), 64 * 1024)
            bos.write(buildWavHeader(sampleRateHz, expectedTotalFrames))
        }

        /**
         * Normalizes `count` overlap-added samples (`accL[i] / accW[i]`, `accR[i] / accW[i]`)
         * and streams them directly to disk as little-endian signed 16-bit stereo PCM.
         */
        fun writeNormalizedChunk(
            accL: FloatArray,
            accR: FloatArray,
            accW: FloatArray,
            count: Int
        ) {
            var idx = 0
            while (idx < count) {
                val batch = minOf(4096, count - idx)
                blockByteBuf.clear()
                for (i in 0 until batch) {
                    val p = idx + i
                    val w = accW[p]
                    val invW = if (w > 1e-6f) 1f / w else 0f
                    val rawL = accL[p] * invW
                    val rawR = accR[p] * invW
                    val l = if (rawL.isFinite()) rawL.coerceIn(-1f, 1f) else 0f
                    val r = if (rawR.isFinite()) rawR.coerceIn(-1f, 1f) else 0f
                    blockByteBuf.putShort((l * 32767f).roundToInt().coerceIn(-32768, 32767).toShort())
                    blockByteBuf.putShort((r * 32767f).roundToInt().coerceIn(-32768, 32767).toShort())
                }
                bos.write(blockByteBuf.array(), 0, batch * 4)
                idx += batch
                writtenFrames += batch
            }
        }

        fun finishAndCommit() {
            if (closed) return
            closed = true
            bos.flush()
            bos.close()

            // Patch exact RIFF / data sizes in the 44-byte header
            RandomAccessFile(tmpFile, "rw").use { raf ->
                raf.seek(0L)
                raf.write(buildWavHeader(sampleRateHz, writtenFrames))
            }
            if (targetFile.exists()) targetFile.delete()
            if (!tmpFile.renameTo(targetFile)) {
                tmpFile.copyTo(targetFile, overwrite = true)
                tmpFile.delete()
            }
        }

        override fun close() {
            if (!closed) {
                closed = true
                runCatching { bos.close() }
                runCatching { if (tmpFile.exists()) tmpFile.delete() }
            }
        }
    }

    internal fun buildWavHeader(sampleRateHz: Int, totalFrames: Long): ByteArray {
        val channels = 2
        val bitsPerSample = 16
        val byteRate = sampleRateHz * channels * (bitsPerSample / 8)
        val blockAlign = (channels * (bitsPerSample / 8)).toShort()
        val dataBytesLong = (totalFrames.coerceAtLeast(0L) * 4L).coerceAtMost(0x7FFF_FF00L)
        val dataBytes = dataBytesLong.toInt()
        val riffSize = 36 + dataBytes

        return ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN).apply {
            put("RIFF".toByteArray(Charsets.US_ASCII))
            putInt(riffSize)
            put("WAVE".toByteArray(Charsets.US_ASCII))
            put("fmt ".toByteArray(Charsets.US_ASCII))
            putInt(16)
            putShort(1) // PCM
            putShort(channels.toShort())
            putInt(sampleRateHz)
            putInt(byteRate)
            putShort(blockAlign)
            putShort(bitsPerSample.toShort())
            put("data".toByteArray(Charsets.US_ASCII))
            putInt(dataBytes)
        }.array()
    }

    /**
     * Writes planar `[left, right]` float audio to a standard 44-byte RIFF PCM-16 Stereo WAV file.
     */
    fun writeStereoWav(
        targetFile: File,
        left: FloatArray,
        right: FloatArray,
        sampleRateHz: Int
    ) {
        val frames = minOf(left.size, right.size)
        val header = buildWavHeader(sampleRateHz, frames.toLong())

        BufferedOutputStream(FileOutputStream(targetFile), 64 * 1024).use { bos ->
            bos.write(header)
            val blockFrames = 4096
            val byteBuf = ByteBuffer.allocate(blockFrames * 4).order(ByteOrder.LITTLE_ENDIAN)
            var idx = 0
            while (idx < frames) {
                val count = minOf(blockFrames, frames - idx)
                byteBuf.clear()
                for (i in 0 until count) {
                    val l = left[idx + i].let { if (it.isFinite()) it.coerceIn(-1f, 1f) else 0f }
                    val r = right[idx + i].let { if (it.isFinite()) it.coerceIn(-1f, 1f) else 0f }
                    byteBuf.putShort((l * 32767f).roundToInt().coerceIn(-32768, 32767).toShort())
                    byteBuf.putShort((r * 32767f).roundToInt().coerceIn(-32768, 32767).toShort())
                }
                bos.write(byteBuf.array(), 0, count * 4)
                idx += count
            }
            bos.flush()
        }
    }

    /** Reads standard 44-byte WAV header duration in milliseconds. */
    fun readWavDurationMs(file: File): Pair<Int, Long> {
        if (!file.exists() || file.length() <= 44L) return 44100 to 0L
        return runCatching {
            RandomAccessFile(file, "r").use { raf ->
                val hdr = ByteArray(44)
                raf.readFully(hdr)
                val bb = ByteBuffer.wrap(hdr).order(ByteOrder.LITTLE_ENDIAN)
                val sampleRate = bb.getInt(24).coerceAtLeast(8000)
                val dataBytes = (file.length() - 44L).coerceAtLeast(0L)
                val frames = dataBytes / 4L
                sampleRate to (frames * 1000L / sampleRate)
            }
        }.getOrDefault(44100 to 0L)
    }
}
