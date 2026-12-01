package com.myplayer.app.playback.usb

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.round
import kotlin.math.roundToInt

/**
 * Lossless PCM container repacking, exact 24-bit float recovery, and TPDF-dithered
 * down-conversion for USB DAC passthrough.
 *
 * - Integer-to-integer packing (`16 -> 16/24/32`, `24 <-> 32`) uses pure bit shifts with zero float math.
 * - `ENCODING_PCM_FLOAT` recovers exact integer steps for both `x / 2^23` decoder scaling and Media3's
 *   `ToFloatPcmAudioProcessor` (`x * (1 / 0x7FFFFFFF)`) scaling.
 * - Down-converting `24/32/Float -> 16` applies lightweight inline TPDF dither (`r1 - r2` in `[-1, 1]` LSB)
 *   to eliminate quantization distortion while keeping digital silence at `0`.
 */
@OptIn(UnstableApi::class)
internal object PassPcm {

    /** Media3's `ToFloatPcmAudioProcessor` int-to-float scale factor. */
    private const val MEDIA3_FLOAT_FACTOR = 1.0 / 0x7FFFFFFF
    private const val INITIAL_DITHER_SEED = 0x12345678

    /** Decoder PCM encodings accepted on the USB passthrough path. */
    val Encodings = setOf(
        C.ENCODING_PCM_16BIT,
        C.ENCODING_PCM_16BIT_BIG_ENDIAN,
        C.ENCODING_PCM_24BIT,
        C.ENCODING_PCM_24BIT_BIG_ENDIAN,
        C.ENCODING_PCM_32BIT,
        C.ENCODING_PCM_32BIT_BIG_ENDIAN,
        C.ENCODING_PCM_FLOAT,
    )

    @Volatile
    private var ditherState: Int = INITIAL_DITHER_SEED

    fun bytesPerSample(encoding: Int): Int = when (encoding) {
        C.ENCODING_PCM_16BIT, C.ENCODING_PCM_16BIT_BIG_ENDIAN -> 2
        C.ENCODING_PCM_24BIT, C.ENCODING_PCM_24BIT_BIG_ENDIAN -> 3
        C.ENCODING_PCM_32BIT, C.ENCODING_PCM_32BIT_BIG_ENDIAN, C.ENCODING_PCM_FLOAT -> 4
        else -> 0
    }

    /**
     * Extracts exact source bit depth from a Media3 [Format] (FLAC `STREAMINFO`, ALAC
     * `ALACSpecificConfig`, or [Format.pcmEncoding]), returning `null` when unknown/lossy.
     */
    fun sourceBitDepth(format: Format?): Int? {
        if (format == null) return null
        return when (format.sampleMimeType) {
            MimeTypes.AUDIO_FLAC -> flacBitDepth(format.initializationData)
                ?: bitDepthFromPcmEncoding(format.pcmEncoding)
            MimeTypes.AUDIO_ALAC -> alacBitDepth(format.initializationData)
                ?: bitDepthFromPcmEncoding(format.pcmEncoding)
            else -> bitDepthFromPcmEncoding(format.pcmEncoding)
        }
    }

    /**
     * Resolves the track's source bit depth using [sourceBitDepth] first, then decoder [encoding],
     * falling back cleanly to `16`.
     */
    fun sourceBits(encoding: Int, source: Format?): Int =
        sourceBitDepth(source) ?: sourceBits(encoding, source?.pcmEncoding)

    fun sourceBits(encoding: Int, fileEncoding: Int? = null): Int {
        if (fileEncoding != null) {
            bitDepthFromPcmEncoding(fileEncoding)?.let { return it }
        }
        return when (encoding) {
            C.ENCODING_PCM_16BIT, C.ENCODING_PCM_16BIT_BIG_ENDIAN -> 16
            C.ENCODING_PCM_24BIT, C.ENCODING_PCM_24BIT_BIG_ENDIAN, C.ENCODING_PCM_FLOAT -> 24
            C.ENCODING_PCM_32BIT, C.ENCODING_PCM_32BIT_BIG_ENDIAN -> 32
            else -> 16
        }
    }

    /**
     * Converts as many whole frames from [input] into caller-owned [output] (little-endian
     * integer PCM of [outBits] bits) with zero heap allocations. Returns `true` when every
     * converted sample remained bit-exact.
     */
    fun convert(
        input: ByteBuffer,
        encoding: Int,
        channels: Int,
        sourceBits: Int,
        outBits: Int,
        output: ByteBuffer,
        muted: Boolean = false,
    ): Boolean = convertInternal(
        src = input,
        srcEncoding = encoding,
        srcChannels = channels,
        srcBits = sourceBits,
        dstBits = outBits,
        dstContainerBits = outBits,
        dstEncoding = pcmEncodingForBits(outBits),
        dst = output,
        muted = muted,
    )

    /**
     * Reusable zero-allocation buffer converter supporting explicit destination bit resolution
     * ([dstBits]), wire slot byte width ([dstSubslot] in `2..4`), and [dstEncoding], writing into
     * caller-supplied [dst].
     */
    fun convertBuffer(
        src: ByteBuffer,
        srcEncoding: Int,
        srcChannels: Int,
        dstBits: Int,
        dstSubslot: Int,
        dstEncoding: Int,
        dst: ByteBuffer,
        srcBits: Int = sourceBits(srcEncoding),
        muted: Boolean = false,
    ): Boolean {
        val containerBits = if (dstSubslot in 2..4) {
            dstSubslot * 8
        } else {
            bytesPerSample(dstEncoding).let { if (it in 2..4) it * 8 else dstBits }
        }
        return convertInternal(
            src = src,
            srcEncoding = srcEncoding,
            srcChannels = srcChannels,
            srcBits = srcBits,
            dstBits = dstBits,
            dstContainerBits = containerBits,
            dstEncoding = dstEncoding,
            dst = dst,
            muted = muted,
        )
    }

    private fun convertInternal(
        src: ByteBuffer,
        srcEncoding: Int,
        srcChannels: Int,
        srcBits: Int,
        dstBits: Int,
        dstContainerBits: Int,
        dstEncoding: Int,
        dst: ByteBuffer,
        muted: Boolean,
    ): Boolean {
        val inBytes = bytesPerSample(srcEncoding)
        val outBytes = dstContainerBits / 8
        if (inBytes == 0 || outBytes !in 2..4 || srcChannels <= 0) return false
        val frames = minOf(
            src.remaining() / (inBytes * srcChannels),
            dst.remaining() / (outBytes * srcChannels),
        )
        if (frames == 0) return true

        val samples = frames * srcChannels
        src.order(byteOrder(srcEncoding))
        dst.order(ByteOrder.LITTLE_ENDIAN)

        if (muted) {
            src.position(src.position() + samples * inBytes)
            writeSilence(dst, samples, dstContainerBits, dstEncoding)
            return true
        }

        val bigEndian = isBigEndian(srcEncoding)
        val dstFloat = dstEncoding == C.ENCODING_PCM_FLOAT
        var exact = true
        var lcg = ditherState

        if (srcEncoding == C.ENCODING_PCM_FLOAT) {
            val effectiveBits = srcBits.coerceIn(1, 24)
            val scale = (1L shl (effectiveBits - 1)).toDouble()
            val scaleFloat = scale.toFloat()
            val shift = 32 - effectiveBits
            val divisor = (1L shl shift).toDouble()
            repeat(samples) {
                val value = src.float
                if (!value.isFinite()) {
                    writeSample(dst, 0, dstContainerBits, dstFloat)
                } else if (dstFloat) {
                    dst.putFloat(value)
                } else if (dstBits == 16) {
                    if (effectiveBits <= 16) {
                        val recovered = recoverInt(value, 32_768.0, 65_536.0)
                        if (isExactInt(value, recovered, 32_768.0f, 16)) {
                            putSample(dst, recovered shl 16, dstContainerBits)
                        } else {
                            exact = false
                            lcg = if (value == 0.0f) {
                                putSample(dst, 0, dstContainerBits)
                                lcg
                            } else {
                                applyTpdf16(lcg, value.toDouble() * 32_768.0, dst, dstContainerBits)
                            }
                        }
                    } else {
                        exact = false
                        lcg = if (value == 0.0f) {
                            putSample(dst, 0, dstContainerBits)
                            lcg
                        } else {
                            applyTpdf16(lcg, value.toDouble() * 32_768.0, dst, dstContainerBits)
                        }
                    }
                } else {
                    val recovered = recoverInt(value, scale, divisor)
                    if (exact && !isExactInt(value, recovered, scaleFloat, shift)) exact = false
                    var sample32 = recovered shl shift
                    if (dstBits == 24) sample32 = sample32 and -0x100
                    putSample(dst, sample32, dstContainerBits)
                }
            }
            ditherState = lcg
            return exact
        }

        // Integer-to-integer / integer-to-float paths: pure integer shifts for int -> int.
        if (srcBits > dstBits && !dstFloat) exact = false
        when (inBytes) {
            2 -> repeat(samples) {
                val sample32 = src.short.toInt() shl 16
                writeSample(dst, sample32, dstContainerBits, dstFloat)
            }
            3 -> if (dstBits == 16 && !dstFloat) {
                exact = false
                repeat(samples) {
                    val sample32 = read24(src, bigEndian) shl 8
                    lcg = if (sample32 == 0) {
                        putSample(dst, 0, dstContainerBits)
                        lcg
                    } else {
                        applyTpdf16(lcg, sample32 / 65_536.0, dst, dstContainerBits)
                    }
                }
            } else {
                repeat(samples) {
                    val sample32 = read24(src, bigEndian) shl 8
                    writeSample(dst, sample32, dstContainerBits, dstFloat)
                }
            }
            4 -> if (dstBits == 16 && !dstFloat) {
                exact = false
                repeat(samples) {
                    val sample32 = src.int
                    lcg = if (sample32 == 0) {
                        putSample(dst, 0, dstContainerBits)
                        lcg
                    } else {
                        applyTpdf16(lcg, sample32 / 65_536.0, dst, dstContainerBits)
                    }
                }
            } else {
                val mask = if (dstBits == 24 && !dstFloat) -0x100 else -1
                repeat(samples) {
                    val sample32 = src.int and mask
                    writeSample(dst, sample32, dstContainerBits, dstFloat)
                }
            }
        }
        ditherState = lcg
        return exact
    }

    private fun applyTpdf16(
        lcg: Int,
        scaledTo16: Double,
        dst: ByteBuffer,
        containerBits: Int,
    ): Int {
        var state = lcg * 1664525 + 1013904223
        val r1 = (state ushr 8) / 16777216.0
        state = state * 1664525 + 1013904223
        val r2 = (state ushr 8) / 16777216.0
        val dithered = (scaledTo16 + (r1 - r2)).roundToInt().coerceIn(-32_768, 32_767)
        putSample(dst, dithered shl 16, containerBits)
        return state
    }

    /** Recovers the signed integer of precision matching [scale] (`2^(bits-1)`) from a normalized float. */
    internal fun recover24(value: Float): Int = recoverInt(value, 8_388_608.0, 256.0)

    internal fun isExact24(value: Float, sample: Int): Boolean = isExactInt(value, sample, 8_388_608.0f, 8)

    private fun recoverInt(value: Float, scale: Double, divisor: Double): Int {
        if (!value.isFinite()) return 0
        val scaled = round(value.toDouble() * 0x7FFFFFFF / divisor)
        return scaled.coerceIn(-scale, scale - 1.0).toInt()
    }

    private fun isExactInt(value: Float, sample: Int, scaleFloat: Float, shift: Int): Boolean =
        value == sample / scaleFloat ||
            value == (MEDIA3_FLOAT_FACTOR * (sample shl shift)).toFloat()

    private fun writeSilence(output: ByteBuffer, samples: Int, containerBits: Int, dstEncoding: Int) {
        if (dstEncoding == C.ENCODING_PCM_FLOAT) {
            repeat(samples) { output.putFloat(0.0f) }
        } else {
            repeat(samples) { putSample(output, 0, containerBits) }
        }
    }

    private fun writeSample(output: ByteBuffer, sample32: Int, containerBits: Int, dstFloat: Boolean) {
        if (dstFloat) {
            output.putFloat((sample32 / 2_147_483_648.0).toFloat())
        } else {
            putSample(output, sample32, containerBits)
        }
    }

    private fun putSample(output: ByteBuffer, sample32: Int, containerBits: Int) {
        when (containerBits) {
            16 -> output.putShort((sample32 shr 16).toShort())
            24 -> {
                output.put((sample32 shr 8).toByte())
                output.put((sample32 shr 16).toByte())
                output.put((sample32 shr 24).toByte())
            }
            else -> output.putInt(sample32)
        }
    }

    private fun read24(input: ByteBuffer, bigEndian: Boolean): Int {
        val a = input.get().toInt() and 0xff
        val b = input.get().toInt() and 0xff
        val c = input.get().toInt()
        return if (bigEndian) {
            (a shl 24 shr 8) or (b shl 8) or (c and 0xff)
        } else {
            (c shl 16) or (b shl 8) or a
        }
    }

    private fun isBigEndian(encoding: Int): Boolean =
        encoding == C.ENCODING_PCM_16BIT_BIG_ENDIAN ||
            encoding == C.ENCODING_PCM_24BIT_BIG_ENDIAN ||
            encoding == C.ENCODING_PCM_32BIT_BIG_ENDIAN

    private fun byteOrder(encoding: Int): ByteOrder =
        if (isBigEndian(encoding)) ByteOrder.BIG_ENDIAN else ByteOrder.LITTLE_ENDIAN

    private fun pcmEncodingForBits(bits: Int): Int = when (bits) {
        16 -> C.ENCODING_PCM_16BIT
        24 -> C.ENCODING_PCM_24BIT
        else -> C.ENCODING_PCM_32BIT
    }

    private fun bitDepthFromPcmEncoding(encoding: Int): Int? = when (encoding) {
        C.ENCODING_PCM_8BIT -> 8
        C.ENCODING_PCM_16BIT, C.ENCODING_PCM_16BIT_BIG_ENDIAN -> 16
        C.ENCODING_PCM_24BIT, C.ENCODING_PCM_24BIT_BIG_ENDIAN -> 24
        C.ENCODING_PCM_32BIT, C.ENCODING_PCM_32BIT_BIG_ENDIAN, C.ENCODING_PCM_FLOAT -> 32
        else -> null
    }

    internal fun flacBitDepth(initializationData: List<ByteArray>): Int? {
        for (csd in initializationData) {
            parseFlacCsdBitDepth(csd)?.let { return it }
        }
        return null
    }

    private fun parseFlacCsdBitDepth(csd: ByteArray): Int? {
        if (csd.size >= 42 &&
            csd[0] == 'f'.code.toByte() &&
            csd[1] == 'L'.code.toByte() &&
            csd[2] == 'a'.code.toByte() &&
            csd[3] == 'C'.code.toByte()
        ) {
            var pos = 4
            while (pos + 4 <= csd.size) {
                val header = csd[pos].toInt() and 0xFF
                val isLast = (header and 0x80) != 0
                val blockType = header and 0x7F
                val blockLen = ((csd[pos + 1].toInt() and 0xFF) shl 16) or
                    ((csd[pos + 2].toInt() and 0xFF) shl 8) or
                    (csd[pos + 3].toInt() and 0xFF)
                val bodyStart = pos + 4
                if (blockType == 0 && blockLen >= 34 && bodyStart + 14 <= csd.size) {
                    return streamInfoBitDepth(csd, bodyStart)
                }
                if (isLast || blockLen < 0 || bodyStart + blockLen > csd.size) break
                pos = bodyStart + blockLen
            }
        }
        if (csd.size >= 38 && (csd[0].toInt() and 0x7F) == 0) {
            val blockLen = ((csd[1].toInt() and 0xFF) shl 16) or
                ((csd[2].toInt() and 0xFF) shl 8) or
                (csd[3].toInt() and 0xFF)
            if (blockLen == 34) {
                return streamInfoBitDepth(csd, 4)
            }
        }
        if (csd.size == 34) {
            return streamInfoBitDepth(csd, 0)
        }
        return null
    }

    private fun streamInfoBitDepth(csd: ByteArray, streamInfoOffset: Int): Int? {
        val b12 = csd[streamInfoOffset + 12].toInt() and 0xFF
        val b13 = csd[streamInfoOffset + 13].toInt() and 0xFF
        val bitsPerSample = (((b12 and 0x01) shl 4) or (b13 ushr 4)) + 1
        return bitsPerSample.takeIf { it in 4..32 }
    }

    internal fun alacBitDepth(initializationData: List<ByteArray>): Int? {
        for (csd in initializationData) {
            parseAlacCsdBitDepth(csd)?.let { return it }
        }
        return null
    }

    private fun parseAlacCsdBitDepth(csd: ByteArray): Int? {
        if (csd.size >= 32) {
            for (i in (csd.size - 32) downTo 0) {
                if (csd[i] == 'a'.code.toByte() &&
                    csd[i + 1] == 'l'.code.toByte() &&
                    csd[i + 2] == 'a'.code.toByte() &&
                    csd[i + 3] == 'c'.code.toByte()
                ) {
                    parseAlacConfigBitDepth(csd, i + 8)?.let { return it }
                }
            }
        }
        if (csd.size == 28 && csd[0] == 0.toByte() && csd[1] == 0.toByte() && csd[2] == 0.toByte() && csd[3] == 0.toByte()) {
            parseAlacConfigBitDepth(csd, 4)?.let { return it }
        }
        if (csd.size >= 24) {
            parseAlacConfigBitDepth(csd, 0)?.let { return it }
        }
        return null
    }

    private fun parseAlacConfigBitDepth(csd: ByteArray, base: Int): Int? {
        if (base < 0 || base + 24 > csd.size) return null
        val compatibleVersion = csd[base + 4].toInt() and 0xFF
        if (compatibleVersion != 0) return null
        val bitDepth = csd[base + 5].toInt() and 0xFF
        return bitDepth.takeIf { it in ValidAlacBitDepths }
    }

    private val ValidAlacBitDepths = setOf(16, 20, 24, 32)
}
