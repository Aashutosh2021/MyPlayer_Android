package com.myplayer.app.myplayerfx.audio

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.util.UnstableApi
import com.myplayer.app.myplayerfx.AudioFxService
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan
import kotlin.math.tanh

enum class SpatialOrbitMode(val label: String) {
    OFF("Off"),
    MODE_8D("8D Audio"),
    MODE_16D("16D Split"),
    MODE_5BAND_SPLIT("Band Split")
}

/**
 * A single fully-customizable frequency band for unrestricted Band Split spatial rotation & widening.
 * Users can enter ANY [minHz] and [maxHz] (1 Hz up to sampleRate * 0.48 Nyquist limit — e.g. 200-400,
 * 400-800, 800-1600, 1600-3200, 3200-6400, 6400-12800, or any custom range).
 */
data class CustomSpatialBand(
    val minHz: Float,
    val maxHz: Float,
    val rotateEnabled: Boolean = true,
    val width: Float = 1.45f,
    val depth: Float = 0.85f,
    val speedHz: Float = 0.12f,
    val angleDeg: Float = 0f
) {
    companion object {
        const val MAX_BANDS = 12

        val DEFAULT_5_BANDS: List<CustomSpatialBand> = listOf(
            CustomSpatialBand(20f, 50f, rotateEnabled = true, width = 1.20f, depth = 0.55f, speedHz = 0.05f, angleDeg = 0f),
            CustomSpatialBand(50f, 150f, rotateEnabled = true, width = 1.35f, depth = 0.75f, speedHz = -0.09f, angleDeg = 72f),
            CustomSpatialBand(150f, 2000f, rotateEnabled = true, width = 1.45f, depth = 0.88f, speedHz = 0.13f, angleDeg = 144f),
            CustomSpatialBand(2000f, 8000f, rotateEnabled = true, width = 1.60f, depth = 0.92f, speedHz = -0.18f, angleDeg = 216f),
            CustomSpatialBand(8000f, 16000f, rotateEnabled = true, width = 1.80f, depth = 0.95f, speedHz = 0.24f, angleDeg = 288f),
        )

        val PRO_OCTAVE_6_BANDS: List<CustomSpatialBand> = listOf(
            CustomSpatialBand(200f, 400f, rotateEnabled = true, width = 1.35f, depth = 0.72f, speedHz = 0.06f, angleDeg = 0f),
            CustomSpatialBand(400f, 800f, rotateEnabled = true, width = 1.45f, depth = 0.80f, speedHz = -0.10f, angleDeg = 60f),
            CustomSpatialBand(800f, 1600f, rotateEnabled = true, width = 1.55f, depth = 0.86f, speedHz = 0.14f, angleDeg = 120f),
            CustomSpatialBand(1600f, 3200f, rotateEnabled = true, width = 1.65f, depth = 0.90f, speedHz = -0.18f, angleDeg = 180f),
            CustomSpatialBand(3200f, 6400f, rotateEnabled = true, width = 1.75f, depth = 0.92f, speedHz = 0.22f, angleDeg = 240f),
            CustomSpatialBand(6400f, 12800f, rotateEnabled = true, width = 1.90f, depth = 0.95f, speedHz = -0.26f, angleDeg = 300f),
        )

        fun serializeList(bands: List<CustomSpatialBand>): String =
            bands.take(MAX_BANDS).joinToString(";") { b ->
                "${b.minHz},${b.maxHz},${if (b.rotateEnabled) 1 else 0},${b.width},${b.depth},${b.speedHz},${b.angleDeg}"
            }

        fun deserializeList(raw: String?): List<CustomSpatialBand> {
            if (raw.isNullOrBlank()) return DEFAULT_5_BANDS
            val parsed = raw.split(";").mapNotNull { entry ->
                val parts = entry.split(",")
                if (parts.size < 7) return@mapNotNull null
                val minHz = parts[0].toFloatOrNull() ?: return@mapNotNull null
                val maxHz = parts[1].toFloatOrNull() ?: return@mapNotNull null
                val rot = parts[2] != "0"
                val w = parts[3].toFloatOrNull() ?: 1.45f
                val d = parts[4].toFloatOrNull() ?: 0.85f
                val s = parts[5].toFloatOrNull() ?: 0.12f
                val a = parts[6].toFloatOrNull() ?: 0f
                CustomSpatialBand(
                    minHz = minHz.coerceAtLeast(1f),
                    maxHz = maxOf(maxHz, minHz + 1f),
                    rotateEnabled = rot,
                    width = w.coerceIn(0f, 2.5f),
                    depth = d.coerceIn(0f, 1f),
                    speedHz = s.coerceIn(-0.45f, 0.45f),
                    angleDeg = a.coerceIn(-180f, 180f)
                )
            }
            return parsed.ifEmpty { DEFAULT_5_BANDS }.take(MAX_BANDS)
        }
    }
}

/**
 * Parameters for MyPlayer's 8D / 16D / Unrestricted Custom Band Split Spatial Orbit
 * + 3-Band Stereo Imager + Master Soundstage Widener + Headphone Surround+ engine.
 */
data class SpatialImager8dParams(
    val orbitMode: SpatialOrbitMode = SpatialOrbitMode.OFF,
    val orbitSpeedHz: Float = 0.12f,
    val orbitDepth: Float = 0.85f,
    val lowOrbitDepth: Float = 0.22f,
    val lowOrbitSpeedHz: Float = 0.06f,
    val lowOrbitAngleDeg: Float = 0f,
    val midOrbitDepth: Float = 0.85f,
    val midOrbitSpeedHz: Float = 0.12f,
    val midOrbitAngleDeg: Float = 0f,
    val highOrbitDepth: Float = 0.85f,
    val highOrbitSpeedHz: Float = -0.16f,
    val highOrbitAngleDeg: Float = 120f,
    // Unrestricted dynamic custom frequency bands (up to 12 simultaneous bands, any Min..Max Hz)
    val customBands: List<CustomSpatialBand> = CustomSpatialBand.DEFAULT_5_BANDS,
    // Master Soundstage Widener (1.0f = normal, 1.55f = wide, 2.2f = ultra-wide)
    val soundstageWidth: Float = 1.0f,
    val imagerEnabled: Boolean = false,
    val lowWidth: Float = 0.0f,
    val midWidth: Float = 1.0f,
    val highWidth: Float = 1.0f,
    val lowCrossoverHz: Float = 160f,
    val highCrossoverHz: Float = 3565f,
    val headphoneSurroundPlus: Boolean = false,
) {
    val isAnyActive: Boolean
        get() = orbitMode != SpatialOrbitMode.OFF || imagerEnabled || headphoneSurroundPlus || soundstageWidth > 1.01f
}

@UnstableApi
@Suppress("DEPRECATION")
class Multiband8d16dAudioProcessor(
    private val service: AudioFxService
) : AudioProcessor {

    private var pendingFormat = AudioProcessor.AudioFormat.NOT_SET
    private var sampleRate = 0
    private var channels = 0

    private var buffer: ByteBuffer = EMPTY_BUFFER
    private var outputBuffer: ByteBuffer = EMPTY_BUFFER
    private var inputEnded = false

    // Smooth wet/dry blend to avoid clicks on toggle
    private var wetMix = 0f

    // Orbit oscillator phases [0..2*PI)
    private var orbitPhase = 0.0
    private var lowOrbitPhase = 0.0
    private var midOrbitPhase = 0.0
    private var highOrbitPhase = 0.0

    // Cached 3-band crossover frequencies
    private var cachedLowHz = -1f
    private var cachedHighHz = -1f

    // 4th-order Linkwitz-Riley (cascaded 2nd-order Butterworth) L/R filters for 3-band Low/Mid/High split
    private val lowLp1L = Biquad(); private val lowLp2L = Biquad()
    private val lowLp1R = Biquad(); private val lowLp2R = Biquad()
    private val lowHp1L = Biquad(); private val lowHp2L = Biquad()
    private val lowHp1R = Biquad(); private val lowHp2R = Biquad()

    private val highLp1L = Biquad(); private val highLp2L = Biquad()
    private val highLp1R = Biquad(); private val highLp2R = Biquad()
    private val highHp1L = Biquad(); private val highHp2L = Biquad()
    private val highHp1R = Biquad(); private val highHp2R = Biquad()

    // Pre-allocated zero-GC pool of 12 independent bandpass spatial channels for unrestricted Custom Band Split
    private val customBandPool = Array(CustomSpatialBand.MAX_BANDS) { CustomBandDspUnit() }

    // Binaural ITD micro-delay rings for 8D/16D modes
    private val itdMidL = FloatArray(ITD_RING_SIZE)
    private val itdMidR = FloatArray(ITD_RING_SIZE)
    private val itdHighL = FloatArray(ITD_RING_SIZE)
    private val itdHighR = FloatArray(ITD_RING_SIZE)
    private var itdWrite = 0

    // 1-pole far-ear head-shadow low-pass state for 8D/16D
    private var shadowMidL = 0f; private var shadowMidR = 0f
    private var shadowHighL = 0f; private var shadowHighR = 0f

    // Headphone Surround+ & Soundstage Widener Haas early-reflection delay line
    private val surroundRingL = FloatArray(SURROUND_RING_SIZE)
    private val surroundRingR = FloatArray(SURROUND_RING_SIZE)
    private var surroundWrite = 0
    private var surroundLpL = 0f
    private var surroundLpR = 0f

    override fun configure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        if (inputAudioFormat.encoding != C.ENCODING_PCM_16BIT || inputAudioFormat.channelCount != 2) {
            pendingFormat = AudioProcessor.AudioFormat.NOT_SET
            return AudioProcessor.AudioFormat.NOT_SET
        }
        pendingFormat = inputAudioFormat
        return inputAudioFormat
    }

    override fun isActive(): Boolean = pendingFormat != AudioProcessor.AudioFormat.NOT_SET

    override fun queueInput(inputBuffer: ByteBuffer) {
        val bytes = inputBuffer.remaining()
        if (bytes == 0) return
        if (sampleRate <= 0 || channels != 2) {
            inputBuffer.position(inputBuffer.limit())
            return
        }

        val params = service.imager8d
        if (service.bitPerfectBypass || (!params.isAnyActive && wetMix <= 0.0001f)) {
            val out = replaceOutputBuffer(bytes)
            out.put(inputBuffer)
            out.flip()
            return
        }

        val lowHz = params.lowCrossoverHz.finiteOr(160f).coerceIn(60f, 500f)
        val highMax = minOf(10_000f, (sampleRate * 0.42f).coerceAtLeast(100f))
        val highMin = maxOf(lowHz + 400f, 1500f).coerceAtMost(highMax)
        val highHz = params.highCrossoverHz.finiteOr(3565f).coerceIn(highMin, highMax)
        if (abs(lowHz - cachedLowHz) > 0.5f || abs(highHz - cachedHighHz) > 0.5f) {
            updateCrossovers(lowHz, highHz)
        }

        val isCustomSplit = params.orbitMode == SpatialOrbitMode.MODE_5BAND_SPLIT
        val activeBands = if (isCustomSplit) params.customBands.take(CustomSpatialBand.MAX_BANDS) else emptyList()
        val bandCount = activeBands.size

        if (isCustomSplit && bandCount > 0) {
            val sr = sampleRate.toDouble()
            val nyqSafe = (sampleRate * 0.48f).coerceAtLeast(1000f)
            for (i in 0 until bandCount) {
                val b = activeBands[i]
                val safeMin = b.minHz.finiteOr(200f).coerceIn(1f, nyqSafe - 2f)
                val safeMax = b.maxHz.finiteOr(safeMin + 200f).coerceIn(safeMin + 1f, nyqSafe)
                customBandPool[i].configure(
                    sr = sr,
                    minHz = safeMin,
                    maxHz = safeMax,
                    rotateEnabled = b.rotateEnabled,
                    width = b.width.finiteOr(1.45f).coerceIn(0f, 2.5f),
                    depth = b.depth.finiteOr(0.85f).coerceIn(0f, 1f),
                    speedHz = b.speedHz.finiteOr(0.12f).coerceIn(-0.45f, 0.45f),
                    angleDeg = b.angleDeg.finiteOr(0f).coerceIn(-180f, 180f)
                )
            }
        }

        val frames = bytes / 4
        val out = replaceOutputBuffer(bytes)
        val scale = 1f / 32768f

        val targetWet = if (params.isAnyActive) 1f else 0f
        val wetStep = 1f / (sampleRate * 0.06f).coerceAtLeast(1f)

        val need3BandSplit = !isCustomSplit && (params.imagerEnabled || params.orbitMode == SpatialOrbitMode.MODE_16D)
        val lowW = if (params.imagerEnabled) params.lowWidth.finiteOr(0f).coerceIn(0f, 2f) else 1f
        val midW = if (params.imagerEnabled) params.midWidth.finiteOr(1f).coerceIn(0f, 2f) else 1f
        val highW = if (params.imagerEnabled) params.highWidth.finiteOr(1f).coerceIn(0f, 2f) else 1f

        val stageWidth = params.soundstageWidth.finiteOr(1.0f).coerceIn(1.0f, 2.2f)
        val stageExtra = (stageWidth - 1.0f).coerceAtLeast(0f)

        val orbitSpeed = params.orbitSpeedHz.finiteOr(0.12f).coerceIn(0.04f, 0.40f).toDouble()
        val phaseInc = (2.0 * PI * orbitSpeed) / sampleRate.toDouble()
        val lowPhaseInc = (2.0 * PI * params.lowOrbitSpeedHz.finiteOr(0.06f).coerceIn(-0.40f, 0.40f).toDouble()) / sampleRate.toDouble()
        val midPhaseInc = (2.0 * PI * params.midOrbitSpeedHz.finiteOr(0.12f).coerceIn(-0.40f, 0.40f).toDouble()) / sampleRate.toDouble()
        val highPhaseInc = (2.0 * PI * params.highOrbitSpeedHz.finiteOr(-0.16f).coerceIn(-0.40f, 0.40f).toDouble()) / sampleRate.toDouble()

        val depth = params.orbitDepth.finiteOr(0.85f).coerceIn(0f, 1f)
        val lowDepth = params.lowOrbitDepth.finiteOr(0.22f).coerceIn(0f, 1f)
        val midDepth = params.midOrbitDepth.finiteOr(0.85f).coerceIn(0f, 1f)
        val highDepth = params.highOrbitDepth.finiteOr(0.85f).coerceIn(0f, 1f)

        val lowAngleOffsetRad = Math.toRadians(params.lowOrbitAngleDeg.finiteOr(0f).coerceIn(-180f, 180f).toDouble())
        val midAngleOffsetRad = Math.toRadians(params.midOrbitAngleDeg.finiteOr(0f).coerceIn(-180f, 180f).toDouble())
        val highAngleOffsetRad = Math.toRadians(params.highOrbitAngleDeg.finiteOr(120f).coerceIn(-180f, 180f).toDouble())

        val maxItdSamples = (0.00068f * sampleRate).coerceIn(2f, (ITD_RING_SIZE - 4).toFloat())
        val shadowAlpha = exp(-2.0 * PI * 2800.0 / sampleRate).toFloat()

        val surroundDelayL = (0.0098f * sampleRate).toInt().coerceIn(8, SURROUND_RING_SIZE - 4)
        val surroundDelayR = (0.0142f * sampleRate).toInt().coerceIn(8, SURROUND_RING_SIZE - 4)
        val surroundLpAlpha = exp(-2.0 * PI * 4600.0 / sampleRate).toFloat()

        for (f in 0 until frames) {
            val dryL = inputBuffer.getShort() * scale
            val dryR = inputBuffer.getShort() * scale

            wetMix = if (targetWet > wetMix) minOf(targetWet, wetMix + wetStep)
            else maxOf(targetWet, wetMix - wetStep)

            var procL: Float
            var procR: Float

            if (isCustomSplit && bandCount > 0) {
                // ── UNRESTRICTED CUSTOM BAND SPLIT (Arbitrary Min..Max Hz per band!) ──
                // Sum each band's extracted dry signal to preserve unassigned residual frequencies cleanly
                var dryBandsSumL = 0f
                var dryBandsSumR = 0f
                var wetBandsSumL = 0f
                var wetBandsSumR = 0f

                for (i in 0 until bandCount) {
                    val unit = customBandPool[i]
                    unit.processFrame(dryL, dryR, itdWrite, maxItdSamples, shadowAlpha)
                    dryBandsSumL += unit.extractedL
                    dryBandsSumR += unit.extractedR
                    wetBandsSumL += unit.outL
                    wetBandsSumR += unit.outR
                }

                // Frequencies outside user's custom ranges stay untouched in the mix
                val residualL = dryL - dryBandsSumL
                val residualR = dryR - dryBandsSumR
                procL = residualL + wetBandsSumL
                procR = residualR + wetBandsSumR
            } else if (need3BandSplit) {
                var loL = lowLp2L.process(lowLp1L.process(dryL))
                var loR = lowLp2R.process(lowLp1R.process(dryR))
                val restL = lowHp2L.process(lowHp1L.process(dryL))
                val restR = lowHp2R.process(lowHp1R.process(dryR))

                var midL = highLp2L.process(highLp1L.process(restL))
                var midR = highLp2R.process(highLp1R.process(restR))
                var hiL = highHp2L.process(highHp1L.process(restL))
                var hiR = highHp2R.process(highHp1R.process(restR))

                if (params.imagerEnabled) {
                    val loM = (loL + loR) * 0.5f; val loS = (loL - loR) * 0.5f * lowW
                    loL = loM + loS; loR = loM - loS

                    val miM = (midL + midR) * 0.5f; val miS = (midL - midR) * 0.5f * midW
                    midL = miM + miS; midR = miM - miS

                    val hiM = (hiL + hiR) * 0.5f; val hiS = (hiL - hiR) * 0.5f * highW
                    hiL = hiM + hiS; hiR = hiM - hiS
                }

                when (params.orbitMode) {
                    SpatialOrbitMode.MODE_16D -> {
                        val bassAngle = lowOrbitPhase + lowAngleOffsetRad
                        val bassPan = (sin(bassAngle) * lowDepth).toFloat().coerceIn(-0.92f, 0.92f)
                        val bassGainL = sqrt(((1f - bassPan) * 0.5f).coerceIn(0.05f, 1f)) * 1.414f
                        val bassGainR = sqrt(((1f + bassPan) * 0.5f).coerceIn(0.05f, 1f)) * 1.414f
                        val outLoL = loL * bassGainL
                        val outLoR = loR * bassGainR

                        val midAngle = midOrbitPhase + midAngleOffsetRad
                        val midPan = (sin(midAngle) * midDepth).toFloat().coerceIn(-0.92f, 0.92f)
                        val midRear = ((1.0 - cos(midAngle)) * 0.5 * midDepth).toFloat()
                        val mSrcL: Float
                        val mSrcR: Float
                        if (params.imagerEnabled) {
                            mSrcL = midL; mSrcR = midR
                        } else {
                            val midMono = (midL + midR) * 0.5f
                            val midSide = (midL - midR) * 0.35f
                            mSrcL = midMono + midSide; mSrcR = midMono - midSide
                        }

                        itdMidL[itdWrite] = mSrcL; itdMidR[itdWrite] = mSrcR
                        val midDelayL = if (midPan > 0f) midPan * maxItdSamples else 0f
                        val midDelayR = if (midPan < 0f) -midPan * maxItdSamples else 0f
                        val mDelL = readRingLinear(itdMidL, itdWrite, midDelayL, ITD_RING_SIZE)
                        val mDelR = readRingLinear(itdMidR, itdWrite, midDelayR, ITD_RING_SIZE)

                        shadowMidL = (1f - shadowAlpha) * mDelL + shadowAlpha * shadowMidL
                        shadowMidR = (1f - shadowAlpha) * mDelR + shadowAlpha * shadowMidR
                        val mShadeL = (maxOf(0f, midPan) * 0.55f + midRear * 0.30f).coerceIn(0f, 0.8f)
                        val mShadeR = (maxOf(0f, -midPan) * 0.55f + midRear * 0.30f).coerceIn(0f, 0.8f)

                        val mGainL = cos((midPan + 1f) * 0.25f * PI.toFloat()) * 1.32f
                        val mGainR = sin((midPan + 1f) * 0.25f * PI.toFloat()) * 1.32f
                        val outMidL = (mDelL + (shadowMidL - mDelL) * mShadeL) * mGainL
                        val outMidR = (mDelR + (shadowMidR - mDelR) * mShadeR) * mGainR

                        val hiAngle = highOrbitPhase + highAngleOffsetRad
                        val hiPan = (sin(hiAngle) * highDepth).toFloat().coerceIn(-0.95f, 0.95f)
                        val hiRear = ((1.0 - cos(hiAngle)) * 0.5 * highDepth).toFloat()
                        itdHighL[itdWrite] = hiL; itdHighR[itdWrite] = hiR
                        val hiDelayL = if (hiPan > 0f) hiPan * maxItdSamples else 0f
                        val hiDelayR = if (hiPan < 0f) -hiPan * maxItdSamples else 0f
                        val hDelL = readRingLinear(itdHighL, itdWrite, hiDelayL, ITD_RING_SIZE)
                        val hDelR = readRingLinear(itdHighR, itdWrite, hiDelayR, ITD_RING_SIZE)

                        shadowHighL = (1f - shadowAlpha) * hDelL + shadowAlpha * shadowHighL
                        shadowHighR = (1f - shadowAlpha) * hDelR + shadowAlpha * shadowHighR
                        val hShadeL = (maxOf(0f, hiPan) * 0.40f + hiRear * 0.20f).coerceIn(0f, 0.65f)
                        val hShadeR = (maxOf(0f, -hiPan) * 0.40f + hiRear * 0.20f).coerceIn(0f, 0.65f)

                        val hGainL = cos((hiPan + 1f) * 0.25f * PI.toFloat()) * 1.35f
                        val hGainR = sin((hiPan + 1f) * 0.25f * PI.toFloat()) * 1.35f
                        val outHiL = (hDelL + (shadowHighL - hDelL) * hShadeL) * hGainL
                        val outHiR = (hDelR + (shadowHighR - hDelR) * hShadeR) * hGainR

                        procL = outLoL + outMidL + outHiL
                        procR = outLoR + outMidR + outHiR
                    }
                    SpatialOrbitMode.MODE_8D -> {
                        val sumL = loL + midL + hiL
                        val sumR = loR + midR + hiR
                        val p = apply8dOrbit(sumL, sumR, orbitPhase, depth, maxItdSamples, shadowAlpha)
                        procL = p.first; procR = p.second
                    }
                    else -> {
                        procL = loL + midL + hiL
                        procR = loR + midR + hiR
                    }
                }
            } else {
                if (params.orbitMode == SpatialOrbitMode.MODE_8D) {
                    val p = apply8dOrbit(dryL, dryR, orbitPhase, depth, maxItdSamples, shadowAlpha)
                    procL = p.first; procR = p.second
                } else {
                    procL = dryL; procR = dryR
                }
            }

            // ── MASTER SOUNDSTAGE WIDENER + HEADPHONE SURROUND+ (Haas Out-of-Head Binaural Stage) ──
            if (params.headphoneSurroundPlus || stageExtra > 0.01f) {
                surroundRingL[surroundWrite] = procL
                surroundRingR[surroundWrite] = procR
                val idxL = (surroundWrite - surroundDelayL + SURROUND_RING_SIZE) and (SURROUND_RING_SIZE - 1)
                val idxR = (surroundWrite - surroundDelayR + SURROUND_RING_SIZE) and (SURROUND_RING_SIZE - 1)
                val refL = surroundRingR[idxR]
                val refR = surroundRingL[idxL]
                surroundLpL = (1f - surroundLpAlpha) * refL + surroundLpAlpha * surroundLpL
                surroundLpR = (1f - surroundLpAlpha) * refR + surroundLpAlpha * surroundLpR

                val surroundBoost = if (params.headphoneSurroundPlus) 0.28f else 0f
                val totalSideGain = (stageWidth + surroundBoost).coerceIn(1.0f, 2.45f)
                val normComp = 1.0f / (1.0f + (totalSideGain - 1.0f) * 0.18f)

                val midS = (procL + procR) * 0.5f
                val sideS = (procL - procR) * 0.5f * totalSideGain

                val haasAmt = (if (params.headphoneSurroundPlus) 0.18f else 0f) + (stageExtra * 0.14f).coerceAtMost(0.18f)
                val crossCancel = haasAmt * 0.35f

                procL = (midS + sideS) * normComp + surroundLpL * haasAmt - surroundLpR * crossCancel
                procR = (midS - sideS) * normComp + surroundLpR * haasAmt - surroundLpL * crossCancel
                surroundWrite = (surroundWrite + 1) and (SURROUND_RING_SIZE - 1)
            }

            itdWrite = (itdWrite + 1) and (ITD_RING_SIZE - 1)
            if (params.orbitMode != SpatialOrbitMode.OFF) {
                orbitPhase = wrapPhase(orbitPhase + phaseInc)
                lowOrbitPhase = wrapPhase(lowOrbitPhase + lowPhaseInc)
                midOrbitPhase = wrapPhase(midOrbitPhase + midPhaseInc)
                highOrbitPhase = wrapPhase(highOrbitPhase + highPhaseInc)
            }

            val finalL = dryL + (procL - dryL) * wetMix
            val finalR = dryR + (procR - dryR) * wetMix
            out.putShort(toPcm(finalL))
            out.putShort(toPcm(finalR))
        }

        if (inputBuffer.hasRemaining()) inputBuffer.position(inputBuffer.limit())
        out.flip()
    }

    private fun apply8dOrbit(
        inL: Float,
        inR: Float,
        phase: Double,
        depth: Float,
        maxItdSamples: Float,
        shadowAlpha: Float
    ): Pair<Float, Float> {
        val pan = (sin(phase) * depth).toFloat().coerceIn(-0.92f, 0.92f)
        val rear = ((1.0 - cos(phase)) * 0.5 * depth).toFloat()
        itdMidL[itdWrite] = inL
        itdMidR[itdWrite] = inR
        val delayL = if (pan > 0f) pan * maxItdSamples else 0f
        val delayR = if (pan < 0f) -pan * maxItdSamples else 0f
        val delL = readRingLinear(itdMidL, itdWrite, delayL, ITD_RING_SIZE)
        val delR = readRingLinear(itdMidR, itdWrite, delayR, ITD_RING_SIZE)

        shadowMidL = (1f - shadowAlpha) * delL + shadowAlpha * shadowMidL
        shadowMidR = (1f - shadowAlpha) * delR + shadowAlpha * shadowMidR
        val shadeL = (maxOf(0f, pan) * 0.50f + rear * 0.30f).coerceIn(0f, 0.78f)
        val shadeR = (maxOf(0f, -pan) * 0.50f + rear * 0.30f).coerceIn(0f, 0.78f)

        val gainL = cos((pan + 1f) * 0.25f * PI.toFloat()) * 1.32f
        val gainR = sin((pan + 1f) * 0.25f * PI.toFloat()) * 1.32f
        val outL = (delL + (shadowMidL - delL) * shadeL) * gainL
        val outR = (delR + (shadowMidR - delR) * shadeR) * gainR
        return outL to outR
    }

    private fun updateCrossovers(lowHz: Float, highHz: Float) {
        cachedLowHz = lowHz
        cachedHighHz = highHz
        if (sampleRate <= 0) return
        val sr = sampleRate.toDouble()
        lowLp1L.setButterworthLowPass(sr, lowHz.toDouble()); lowLp2L.setButterworthLowPass(sr, lowHz.toDouble())
        lowLp1R.setButterworthLowPass(sr, lowHz.toDouble()); lowLp2R.setButterworthLowPass(sr, lowHz.toDouble())
        lowHp1L.setButterworthHighPass(sr, lowHz.toDouble()); lowHp2L.setButterworthHighPass(sr, lowHz.toDouble())
        lowHp1R.setButterworthHighPass(sr, lowHz.toDouble()); lowHp2R.setButterworthHighPass(sr, lowHz.toDouble())

        highLp1L.setButterworthLowPass(sr, highHz.toDouble()); highLp2L.setButterworthLowPass(sr, highHz.toDouble())
        highLp1R.setButterworthLowPass(sr, highHz.toDouble()); highLp2R.setButterworthLowPass(sr, highHz.toDouble())
        highHp1L.setButterworthHighPass(sr, highHz.toDouble()); highHp2L.setButterworthHighPass(sr, highHz.toDouble())
        highHp1R.setButterworthHighPass(sr, highHz.toDouble()); highHp2R.setButterworthHighPass(sr, highHz.toDouble())
    }

    private fun replaceOutputBuffer(size: Int): ByteBuffer {
        if (buffer.capacity() < size) {
            buffer = ByteBuffer.allocateDirect(size).order(ByteOrder.nativeOrder())
        } else {
            buffer.clear()
        }
        outputBuffer = buffer
        return buffer
    }

    override fun queueEndOfStream() {
        inputEnded = true
    }

    override fun getOutput(): ByteBuffer {
        val out = outputBuffer
        outputBuffer = EMPTY_BUFFER
        return out
    }

    override fun isEnded(): Boolean = inputEnded && outputBuffer === EMPTY_BUFFER

    @Deprecated("Deprecated in Java")
    override fun flush() {
        outputBuffer = EMPTY_BUFFER
        inputEnded = false
        val format = pendingFormat
        if (format != AudioProcessor.AudioFormat.NOT_SET) {
            if (format.sampleRate != sampleRate || format.channelCount != channels) {
                sampleRate = format.sampleRate
                channels = format.channelCount
                cachedLowHz = -1f
                cachedHighHz = -1f
                for (unit in customBandPool) unit.invalidateCache()
            }
        }
        clearFilterStates()
        wetMix = if (service.imager8d.isAnyActive) 1f else 0f
    }

    override fun reset() {
        flush()
        pendingFormat = AudioProcessor.AudioFormat.NOT_SET
        sampleRate = 0
        channels = 0
        orbitPhase = 0.0
        lowOrbitPhase = 0.0
        midOrbitPhase = 0.0
        highOrbitPhase = 0.0
        for (unit in customBandPool) unit.resetPhase()
    }

    private fun clearFilterStates() {
        lowLp1L.clear(); lowLp2L.clear(); lowLp1R.clear(); lowLp2R.clear()
        lowHp1L.clear(); lowHp2L.clear(); lowHp1R.clear(); lowHp2R.clear()
        highLp1L.clear(); highLp2L.clear(); highLp1R.clear(); highLp2R.clear()
        highHp1L.clear(); highHp2L.clear(); highHp1R.clear(); highHp2R.clear()

        for (unit in customBandPool) unit.clear()

        itdMidL.fill(0f); itdMidR.fill(0f); itdHighL.fill(0f); itdHighR.fill(0f)
        surroundRingL.fill(0f); surroundRingR.fill(0f)
        itdWrite = 0; surroundWrite = 0
        shadowMidL = 0f; shadowMidR = 0f; shadowHighL = 0f; shadowHighR = 0f
        surroundLpL = 0f; surroundLpR = 0f
    }

    /**
     * Zero-allocation DSP unit for a single arbitrary [minHz..maxHz] custom frequency band:
     * 4th-order Linkwitz-Riley Bandpass (HP4 @ minHz + LP4 @ maxHz) + Mid/Side Stereo Widener
     * + Woodworth Binaural ITD + Head-Shadow 360° Orbit.
     */
    private class CustomBandDspUnit {
        private val hp1L = Biquad(); private val hp2L = Biquad()
        private val hp1R = Biquad(); private val hp2R = Biquad()
        private val lp1L = Biquad(); private val lp2L = Biquad()
        private val lp1R = Biquad(); private val lp2R = Biquad()

        private val itdL = FloatArray(ITD_RING_SIZE)
        private val itdR = FloatArray(ITD_RING_SIZE)
        private var shadowL = 0f
        private var shadowR = 0f

        private var cachedSr = -1.0
        private var cachedMinHz = -1f
        private var cachedMaxHz = -1f
        private var useHp = false
        private var useLp = false

        private var rotateEnabled = true
        private var width = 1.45f
        private var depth = 0.85f
        private var phaseInc = 0.0
        private var angleOffsetRad = 0.0
        private var phase = 0.0
        private var useBinauralItd = true

        var extractedL = 0f; private set
        var extractedR = 0f; private set
        var outL = 0f; private set
        var outR = 0f; private set

        fun configure(
            sr: Double,
            minHz: Float,
            maxHz: Float,
            rotateEnabled: Boolean,
            width: Float,
            depth: Float,
            speedHz: Float,
            angleDeg: Float
        ) {
            this.rotateEnabled = rotateEnabled
            this.width = width
            this.depth = depth
            this.phaseInc = (2.0 * PI * speedHz.toDouble()) / sr
            this.angleOffsetRad = Math.toRadians(angleDeg.toDouble())
            this.useBinauralItd = maxHz > 180f

            if (sr != cachedSr || abs(minHz - cachedMinHz) > 0.5f || abs(maxHz - cachedMaxHz) > 0.5f) {
                cachedSr = sr
                cachedMinHz = minHz
                cachedMaxHz = maxHz
                useHp = minHz > 18f
                useLp = maxHz < (sr * 0.46)
                if (useHp) {
                    hp1L.setButterworthHighPass(sr, minHz.toDouble()); hp2L.setButterworthHighPass(sr, minHz.toDouble())
                    hp1R.setButterworthHighPass(sr, minHz.toDouble()); hp2R.setButterworthHighPass(sr, minHz.toDouble())
                }
                if (useLp) {
                    lp1L.setButterworthLowPass(sr, maxHz.toDouble()); lp2L.setButterworthLowPass(sr, maxHz.toDouble())
                    lp1R.setButterworthLowPass(sr, maxHz.toDouble()); lp2R.setButterworthLowPass(sr, maxHz.toDouble())
                }
            }
        }

        fun processFrame(inL: Float, inR: Float, itdWrite: Int, maxItdSamples: Float, shadowAlpha: Float) {
            var bL = inL
            var bR = inR
            if (useHp) {
                bL = hp2L.process(hp1L.process(bL))
                bR = hp2R.process(hp1R.process(bR))
            }
            if (useLp) {
                bL = lp2L.process(lp1L.process(bL))
                bR = lp2R.process(lp1R.process(bR))
            }
            extractedL = bL
            extractedR = bR

            // Per-band Mid/Side Stereo Widening
            val mid = (bL + bR) * 0.5f
            val side = (bL - bR) * 0.5f * width
            val wL = mid + side
            val wR = mid - side

            itdL[itdWrite] = wL
            itdR[itdWrite] = wR

            if (!rotateEnabled || depth <= 0.001f) {
                outL = wL
                outR = wR
            } else if (!useBinauralItd) {
                // Sub/Low bass equal-power smooth orbit
                val pan = (sin(phase + angleOffsetRad) * depth).toFloat().coerceIn(-0.90f, 0.90f)
                val gL = sqrt(((1f - pan) * 0.5f).coerceIn(0.05f, 1f)) * 1.414f
                val gR = sqrt(((1f + pan) * 0.5f).coerceIn(0.05f, 1f)) * 1.414f
                outL = wL * gL
                outR = wR * gR
            } else {
                // Mid / High / Air full binaural ITD + head-shadow orbit
                val ang = phase + angleOffsetRad
                val pan = (sin(ang) * depth).toFloat().coerceIn(-0.95f, 0.95f)
                val rear = ((1.0 - cos(ang)) * 0.5 * depth).toFloat()
                val dL = readRingLinear(itdL, itdWrite, if (pan > 0f) pan * maxItdSamples else 0f, ITD_RING_SIZE)
                val dR = readRingLinear(itdR, itdWrite, if (pan < 0f) -pan * maxItdSamples else 0f, ITD_RING_SIZE)
                shadowL = (1f - shadowAlpha) * dL + shadowAlpha * shadowL
                shadowR = (1f - shadowAlpha) * dR + shadowAlpha * shadowR
                val shL = (maxOf(0f, pan) * 0.42f + rear * 0.22f).coerceIn(0f, 0.68f)
                val shR = (maxOf(0f, -pan) * 0.42f + rear * 0.22f).coerceIn(0f, 0.68f)
                val gL = cos((pan + 1f) * 0.25f * PI.toFloat()) * 1.34f
                val gR = sin((pan + 1f) * 0.25f * PI.toFloat()) * 1.34f
                outL = (dL + (shadowL - dL) * shL) * gL
                outR = (dR + (shadowR - dR) * shR) * gR
            }

            phase = wrapPhase(phase + phaseInc)
        }

        fun invalidateCache() {
            cachedSr = -1.0
        }

        fun resetPhase() {
            phase = 0.0
        }

        fun clear() {
            hp1L.clear(); hp2L.clear(); hp1R.clear(); hp2R.clear()
            lp1L.clear(); lp2L.clear(); lp1R.clear(); lp2R.clear()
            itdL.fill(0f); itdR.fill(0f)
            shadowL = 0f; shadowR = 0f
            extractedL = 0f; extractedR = 0f; outL = 0f; outR = 0f
        }
    }

    /** Direct Form II Transposed 2nd-order Butterworth section (cascaded x2 = Linkwitz-Riley 4th-order). */
    private class Biquad {
        private var b0 = 1.0; private var b1 = 0.0; private var b2 = 0.0
        private var a1 = 0.0; private var a2 = 0.0
        private var z1 = 0.0; private var z2 = 0.0

        fun setButterworthLowPass(sampleRate: Double, freqHz: Double) {
            val k = tan(PI * (freqHz / sampleRate).coerceIn(0.00005, 0.48))
            val norm = 1.0 / (1.0 + SQRT2 * k + k * k)
            b0 = k * k * norm
            b1 = 2.0 * b0
            b2 = b0
            a1 = 2.0 * (k * k - 1.0) * norm
            a2 = (1.0 - SQRT2 * k + k * k) * norm
        }

        fun setButterworthHighPass(sampleRate: Double, freqHz: Double) {
            val k = tan(PI * (freqHz / sampleRate).coerceIn(0.00005, 0.48))
            val norm = 1.0 / (1.0 + SQRT2 * k + k * k)
            b0 = 1.0 * norm
            b1 = -2.0 * b0
            b2 = b0
            a1 = 2.0 * (k * k - 1.0) * norm
            a2 = (1.0 - SQRT2 * k + k * k) * norm
        }

        fun process(input: Float): Float {
            val x = input.toDouble()
            val y = b0 * x + z1
            z1 = b1 * x - a1 * y + z2
            z2 = b2 * x - a2 * y
            return y.toFloat()
        }

        fun clear() {
            z1 = 0.0
            z2 = 0.0
        }

        companion object {
            private const val SQRT2 = 1.4142135623730951
        }
    }

    companion object {
        private val EMPTY_BUFFER: ByteBuffer = ByteBuffer.allocateDirect(0).order(ByteOrder.nativeOrder())
        private const val ITD_RING_SIZE = 128 // power of 2
        private const val SURROUND_RING_SIZE = 4096 // power of 2 (covers ~21ms even at 192kHz)
        private const val KNEE = 0.90f

        private fun wrapPhase(p: Double): Double {
            var res = p % (2.0 * PI)
            if (res < 0.0) res += 2.0 * PI
            return res
        }

        private fun readRingLinear(ring: FloatArray, writeIdx: Int, delaySamples: Float, size: Int): Float {
            val mask = size - 1
            val whole = delaySamples.toInt()
            val frac = delaySamples - whole
            val p0 = (writeIdx - whole + size) and mask
            val p1 = (p0 - 1 + size) and mask
            return ring[p0] + (ring[p1] - ring[p0]) * frac
        }

        private fun Float.finiteOr(fallback: Float): Float = if (isFinite()) this else fallback

        private fun toPcm(sample: Float): Short {
            if (!sample.isFinite()) return 0
            val a = abs(sample)
            val shaped = if (a <= KNEE) sample else {
                (KNEE + (1f - KNEE) * tanh((a - KNEE) / (1f - KNEE))) * if (sample < 0) -1f else 1f
            }
            if (!shaped.isFinite()) return 0
            return (shaped * 32767f).roundToInt().coerceIn(-32768, 32767).toShort()
        }
    }
}