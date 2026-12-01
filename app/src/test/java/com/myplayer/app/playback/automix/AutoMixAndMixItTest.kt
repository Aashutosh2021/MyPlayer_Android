package com.myplayer.app.playback.automix

import com.myplayer.app.data.local.entity.PlaylistTransitionEntity
import com.myplayer.app.mixit.MixItBeatMatchMode
import com.myplayer.app.mixit.MixItEffect
import com.myplayer.app.mixit.MixItPlanner
import com.myplayer.app.mixit.MixItPreset
import com.myplayer.app.mixit.MixItScriptEvaluator
import com.myplayer.app.mixit.MixItSpec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AutoMixAndMixItTest {

    @Test
    fun camelotClassifierEvaluatesLocksAndDissonance() {
        val k8A = AutoMixCamelotClassifier.parseToCamelotKey("8A")
        val k8B = AutoMixCamelotClassifier.parseToCamelotKey("C Major")
        val k9A = AutoMixCamelotClassifier.parseToCamelotKey("E minor")
        val k3B = AutoMixCamelotClassifier.parseToCamelotKey("Db major")

        assertTrue(k8A.isValid)
        assertEquals("8B", k8B.code)
        assertEquals("9A", k9A.code)
        assertEquals("3B", k3B.code)

        val same = AutoMixCamelotClassifier.evaluateCompatibility(k8A, k8A)
        val rel = AutoMixCamelotClassifier.evaluateCompatibility(k8A, k8B)
        val step = AutoMixCamelotClassifier.evaluateCompatibility(k8A, k9A)
        val clash = AutoMixCamelotClassifier.evaluateCompatibility(k8A, k3B)

        assertEquals(HarmonicCompatibilityTier.PERFECT_LOCK, same.tier)
        assertEquals(HarmonicCompatibilityTier.PERFECT_LOCK, rel.tier)
        assertEquals(HarmonicCompatibilityTier.PERFECT_LOCK, step.tier)
        assertEquals(HarmonicCompatibilityTier.DISSONANT, clash.tier)
        assertTrue(same.score > clash.score)
    }

    @Test
    fun crossmixPlannerAlignsBeatGridAndRespectsVocalGaps() {
        val beatMs = 500L // 120 BPM
        val outBeats = LongArray(400) { it * beatMs }
        val inBeats = LongArray(200) { it * beatMs }
        val bars = IntArray(100) { it * 4 }

        fun makeAnalysis(beats: LongArray, totalMs: Long) = TrackAnalysis(
            analyzedMs = totalMs,
            complete = true,
            bpm = 120f,
            bpmConfidence = 0.9f,
            beatsMs = beats,
            barBeats = bars.filter { it < beats.size }.toIntArray(),
            sectionBars = intArrayOf(0, 16, 32),
            key = "A minor",
            keyConfidence = 0.85f,
            leadingSilenceEndMs = 0L,
            trailingSilenceStartMs = totalMs - 2_000L,
            energy = FloatArray((totalMs / 1000L).toInt().coerceAtLeast(10)) { 0.6f },
            bass = FloatArray((totalMs / 1000L).toInt().coerceAtLeast(10)) { 0.5f },
            brightness = FloatArray((totalMs / 1000L).toInt().coerceAtLeast(10)) { 2500f },
            vibe = Vibe(energy = 0.7f, danceability = 0.8f, brightness = 0.5f, bassWeight = 0.6f, minor = true),
            vocal = FloatArray((totalMs / 1000L).toInt().coerceAtLeast(10)) { if (it in 180..192) 0.85f else 0.1f },
            waveform = FloatArray((totalMs / 1000L * 32).toInt().coerceAtLeast(32)) { 0.6f },
        )

        val outAnalysis = makeAnalysis(outBeats, 200_000L)
        val inAnalysis = makeAnalysis(inBeats, 100_000L)
        val plan = CrossmixPlanner.plan(
            outgoing = CrossmixTrackInput("songA", 200_000L, outAnalysis, "[03:05.00] Singing line"),
            incoming = CrossmixTrackInput("songB", 100_000L, inAnalysis, "[00:08.00] Incoming vocal"),
            settings = CrossmixSettings.Default,
        )

        assertTrue(plan.lengthBeats >= 8)
        assertTrue(plan.outStartMs in 170_000L..198_000L)
        assertTrue(plan.beatMatched)
    }

    @Test
    fun mixItEvaluatorProducesCleanBoundariesAndAllPresetsApply() {
        val base = PlaylistTransitionEntity(
            playlistId = 1L,
            fromSongId = "a",
            toSongId = "b",
            outStartMs = 150_000L,
            inStartMs = 4_000L,
        )
        for (preset in MixItPreset.entries) {
            val applied = preset.applyTo(base, beatMs = 500.0)
            val spec = MixItSpec.from(applied)
            val fx = FxParams()

            // Before beat 0: Outgoing untouched, Incoming silent
            MixItScriptEvaluator.evaluate(spec, CrossmixRole.Outgoing, -1f, preset.durationBeats.toFloat(), preset.durationBeats * preset.swapFrac, fx)
            assertEquals(1f, fx.gain, 1e-4f)
            MixItScriptEvaluator.evaluate(spec, CrossmixRole.Incoming, -0.5f, preset.durationBeats.toFloat(), preset.durationBeats * preset.swapFrac, fx)
            assertEquals(0f, fx.gain, 1e-4f)

            // Settled well after end: Incoming open & untouched
            MixItScriptEvaluator.evaluate(spec, CrossmixRole.Incoming, preset.durationBeats + 5f, preset.durationBeats.toFloat(), preset.durationBeats * preset.swapFrac, fx)
            assertEquals(1f, fx.gain, 1e-4f)
            assertFalse(fx.bassCut > 0.01f)
        }

        val customPlan = MixItPlanner.buildPlan(
            transition = base.copy(
                outEffect = MixItEffect.ECHO.name,
                inEffect = MixItEffect.HIGH_PASS.name,
                beatMatchMode = MixItBeatMatchMode.MATCH_OUT.name,
            ),
            outDurationMs = 180_000L,
            inDurationMs = 180_000L,
            outAnalysis = null,
            inAnalysis = null,
        )
        assertEquals(8_000L, (customPlan.effectiveLengthBeats * customPlan.outBeatMs).toLong())
    }
}
