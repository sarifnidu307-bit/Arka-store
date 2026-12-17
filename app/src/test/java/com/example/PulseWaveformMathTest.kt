package com.example

import com.example.audio.DetectedPolarity
import com.example.audio.PolaritySelection
import com.example.audio.PulseWaveformMath
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
import kotlin.random.Random

class PulseWaveformMathTest {

    @Test
    fun broadbandImpulse_hasZeroDcOffsetExact180InversionAndMultiBandEnergy() {
        val sampleRate = 48000
        val pos = PulseWaveformMath.synthesizeBroadbandImpulse(
            sampleRate = sampleRate,
            polarityPositive = true,
            impulseDurationMs = 18f
        )
        val neg = PulseWaveformMath.synthesizeBroadbandImpulse(
            sampleRate = sampleRate,
            polarityPositive = false,
            impulseDurationMs = 18f
        )

        assertEquals(pos.size, neg.size)
        val posPeak = PulseWaveformMath.computePeakAmplitude(pos)
        val negPeak = PulseWaveformMath.computePeakAmplitude(neg)
        assertTrue("Impulse must contain non-zero samples", posPeak > 0.9f && negPeak > 0.9f)

        val posMean = pos.sum() / pos.size.toFloat()
        val negMean = neg.sum() / neg.size.toFloat()
        assertTrue("Positive impulse DC mean must be near 0, got $posMean", abs(posMean) < 0.002f)
        assertTrue("Negative impulse DC mean must be near 0, got $negMean", abs(negMean) < 0.002f)

        // Exact 180-degree inversion
        for (i in pos.indices) {
            assertEquals(-pos[i], neg[i], 1e-6f)
        }

        // Verify broadband crossover bands (LOW, MID, HIGH) all contain coherent positive energy
        val framedPos = FloatArray(2048)
        for (i in pos.indices) framedPos[300 + i] = pos[i]
        val crossover = PulseWaveformMath.analyzeCrossoverResponse(
            centeredFrame = framedPos,
            sampleRate = sampleRate,
            onsetIndex = 310,
            noiseThreshold = 0.02f
        )
        assertTrue("LOW band should be present", crossover.lowBand.isPresent)
        assertTrue("MID band should be present", crossover.midBand.isPresent)
        assertTrue("HIGH band should be present", crossover.highBand.isPresent)
        assertEquals("LOW=${crossover.lowBand}", DetectedPolarity.POSITIVE, crossover.lowBand.polarity)
        assertEquals("MID=${crossover.midBand}", DetectedPolarity.POSITIVE, crossover.midBand.polarity)
        assertEquals("HIGH=${crossover.highBand}", DetectedPolarity.POSITIVE, crossover.highBand.polarity)
    }

    @Test
    fun shortTestSound_containsNonZeroAudibleSamples() {
        val testSound = PulseWaveformMath.synthesizeShortTestSound(sampleRate = 48000, durationMs = 500)
        val peak = PulseWaveformMath.computePeakAmplitude(testSound)
        assertTrue("Test sound peak must be >= 0.7, got $peak", peak >= 0.7f)
        assertEquals(0f, PulseWaveformMath.computePeakAmplitude(FloatArray(512)), 1e-6f)
    }

    @Test
    fun analyzePolarityFrame_detectsDelayedPositiveBroadbandImpulseAndCompensatesDelay() {
        val sampleRate = 44100
        val impulse = PulseWaveformMath.synthesizeBroadbandImpulse(
            sampleRate = sampleRate,
            polarityPositive = true,
            impulseDurationMs = 18f
        )
        for (lag in listOf(150, 850)) {
            val buffer = FloatArray(2048)
            for (i in impulse.indices) {
                buffer[lag + i] = 0.72f * impulse[i]
            }

            val result = PulseWaveformMath.analyzePolarityFrame(
                rawSamples = buffer,
                sampleRate = sampleRate,
                targetFilter = PolaritySelection.BOTH,
                referenceTemplate = impulse
            )
            assertEquals("Failed for lag=$lag", DetectedPolarity.POSITIVE, result.polarity)
            assertTrue("Correlation score should be > 0.7, got ${result.crossCorrelationScore}", result.crossCorrelationScore > 0.7f)
            assertTrue("Confidence should be >= 65%, got ${result.confidencePercent}", result.confidencePercent >= 65)
            val expectedLagMs = (lag * 1000f) / sampleRate
            assertTrue(
                "Expected lag ~$expectedLagMs ms, got ${result.arrivalLagMs}",
                result.arrivalLagMs != null && abs(result.arrivalLagMs!! - expectedLagMs) < 1.0f
            )
        }
    }

    @Test
    fun analyzePolarityFrame_distinguishesNegativeInversionFromTimeDelay() {
        val sampleRate = 44100
        val posRef = PulseWaveformMath.synthesizeBroadbandImpulse(
            sampleRate = sampleRate,
            polarityPositive = true,
            impulseDurationMs = 18f
        )
        val negImpulse = PulseWaveformMath.synthesizeBroadbandImpulse(
            sampleRate = sampleRate,
            polarityPositive = false,
            impulseDurationMs = 18f
        )
        for (lag in listOf(150, 850)) {
            val buffer = FloatArray(2048)
            for (i in negImpulse.indices) {
                buffer[lag + i] = 0.72f * negImpulse[i]
            }

            val result = PulseWaveformMath.analyzePolarityFrame(
                rawSamples = buffer,
                sampleRate = sampleRate,
                targetFilter = PolaritySelection.BOTH,
                referenceTemplate = posRef
            )
            assertEquals("Failed for lag=$lag", DetectedPolarity.NEGATIVE, result.polarity)
            assertTrue("Correlation score should be < -0.7, got ${result.crossCorrelationScore}", result.crossCorrelationScore < -0.7f)
            assertTrue("Confidence should be >= 65%, got ${result.confidencePercent}", result.confidencePercent >= 65)
        }
    }

    @Test
    fun calibrationProfile_rejectsSignalsBelowCalibratedNoiseFloor() {
        val rng = Random(7)
        val roomNoise = FloatArray(2048) { (rng.nextFloat() * 2f - 1f) * 0.04f }
        val cal = PulseWaveformMath.computeCalibrationProfile(roomNoise)
        assertTrue(cal.isCalibrated)

        // Weak pulse at 0.04 amplitude is below 2.2x calibrated noise floor -> must return UNKNOWN
        val impulse = PulseWaveformMath.synthesizeBroadbandImpulse(44100, polarityPositive = true)
        val weakBuffer = FloatArray(2048)
        for (i in impulse.indices) weakBuffer[200 + i] = 0.04f * impulse[i]

        val result = PulseWaveformMath.analyzePolarityFrame(
            rawSamples = weakBuffer,
            sampleRate = 44100,
            calibration = cal
        )
        assertEquals(DetectedPolarity.UNKNOWN, result.polarity)
        assertFalse(result.crossoverResponse.highBand.isPresent)
    }

    @Test
    fun analyzePolarityFrame_returnsUnknownOnBroadbandNoise() {
        val rng = Random(99)
        val whiteNoise = FloatArray(2048) { (rng.nextFloat() * 2f - 1f) * 0.35f }
        val result = PulseWaveformMath.analyzePolarityFrame(whiteNoise, sampleRate = 44100)
        assertEquals(DetectedPolarity.UNKNOWN, result.polarity)
    }

    @Test
    fun analyzePolarityFrame_returnsUnknownOnSilence() {
        val silence = FloatArray(2048) { 0.001f }
        val result = PulseWaveformMath.analyzePolarityFrame(silence)
        assertEquals(DetectedPolarity.UNKNOWN, result.polarity)
    }

    @Test
    fun analyzePolarityFrame_returnsUnknownOnSymmetricSineWave() {
        val sampleRate = 44100
        val sine = FloatArray(2048) { i ->
            (0.6 * sin(2.0 * PI * 440.0 * i / sampleRate)).toFloat()
        }
        val result = PulseWaveformMath.analyzePolarityFrame(sine, sampleRate = sampleRate)
        assertEquals(DetectedPolarity.UNKNOWN, result.polarity)
    }

    @Test
    fun analyzePolarityFrame_stripsDcBiasBeforeAnalysis() {
        val dcBiasedSilence = FloatArray(2048) { i ->
            0.5f + if (i % 2 == 0) 0.002f else -0.002f
        }
        val result = PulseWaveformMath.analyzePolarityFrame(dcBiasedSilence)
        assertEquals(DetectedPolarity.UNKNOWN, result.polarity)
    }
}
