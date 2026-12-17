package com.example.audio

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

data class CrossCorrelationMatch(
    val bestPositiveScore: Float,
    val bestNegativeScore: Float,
    val bestLagSamples: Int,
    val signedBestScore: Float,
    val polarityDominance: Float
)

data class PolarityAnalysisResult(
    val polarity: DetectedPolarity,
    val qualityPercent: Int,
    val confidencePercent: Int,
    val crossCorrelationScore: Float,
    val arrivalLagMs: Float?,
    val rms: Float,
    val dbfs: Float,
    val normalizedLevel: Float,
    val positivePeak: Float,
    val negativePeak: Float,
    val crossoverResponse: CrossoverResponse,
    val detailMessage: String
)

data class CalibrationProfile(
    val dcOffset: Float = 0f,
    val noiseFloorPeak: Float = 0.008f,
    val noiseFloorDb: Float = -52f,
    val isCalibrated: Boolean = false
)

object PulseWaveformMath {
    const val DEFAULT_SAMPLE_RATE = 44100
    private const val MIN_ANALYSIS_PEAK = 0.028f
    private const val MIN_SNR_RATIO = 2.1f
    private const val MIN_CORR_THRESHOLD = 0.36f
    private const val MIN_CORR_DOMINANCE = 0.14f

    /**
     * Synthesizes the shared **Broadband Audio Impulse** reference waveform used by both
     * Transmitter (signal emission) and Receiver (normalized cross-correlation matching).
     *
     * - Positive and Negative are exact 180-degree amplitude inversions (`neg[i] == -pos[i]`).
     */
    fun synthesizeBroadbandImpulse(
        sampleRate: Int = DEFAULT_SAMPLE_RATE,
        polarityPositive: Boolean,
        impulseDurationMs: Float = 18f
    ): FloatArray {
        val totalSamples = ((sampleRate * (impulseDurationMs / 1000f)).roundToInt()).coerceAtLeast(128)
        val attackSamples = ((sampleRate * 0.0026f).roundToInt()).coerceIn(24, totalSamples / 3)
        val decaySamples = (totalSamples - attackSamples).coerceAtLeast(32)

        val rawAttack = DoubleArray(attackSamples)
        val centerIdx = attackSamples * 0.32
        val narrowSigma = max(2.0, sampleRate * 0.00018)
        val midSigma = max(6.0, sampleRate * 0.00075)

        var maxAttack = 0.0
        for (i in 0 until attackSamples) {
            val d = i - centerIdx
            val hannWindow = sin(PI * (i + 0.5) / attackSamples.toDouble())
            val highSpike = exp(-(d * d) / (2.0 * narrowSigma * narrowSigma))
            val midLobe = exp(-(d * d) / (2.0 * midSigma * midSigma))
            val combined = (0.55 * highSpike + 0.30 * midLobe + 0.25 * hannWindow) * hannWindow
            rawAttack[i] = combined
            if (combined > maxAttack) maxAttack = combined
        }

        val buffer = FloatArray(totalSamples)
        var posIntegral = 0.0
        val attackNorm = if (maxAttack > 1e-9) 1.0 / maxAttack else 1.0
        for (i in 0 until attackSamples) {
            val v = (rawAttack[i] * attackNorm).coerceIn(0.0, 1.0)
            buffer[i] = v.toFloat()
            posIntegral += v
        }

        val rawTail = DoubleArray(decaySamples)
        var tailIntegral = 0.0
        for (j in 0 until decaySamples) {
            val u = (j + 0.5) / decaySamples.toDouble()
            val v = sin(PI * u) * exp(-2.7 * u)
            rawTail[j] = v
            tailIntegral += v
        }

        val tailScale = if (tailIntegral > 1e-9) posIntegral / tailIntegral else 0.0
        for (j in 0 until decaySamples) {
            buffer[attackSamples + j] = (-rawTail[j] * tailScale).toFloat().coerceIn(-1f, 1f)
        }

        if (!polarityPositive) {
            for (i in buffer.indices) {
                buffer[i] = -buffer[i]
            }
        }
        return buffer
    }

    fun synthesizeShortTestSound(
        sampleRate: Int = DEFAULT_SAMPLE_RATE,
        durationMs: Int = 500
    ): FloatArray {
        val totalSamples = ((sampleRate * durationMs) / 1000).coerceAtLeast(512)
        val buffer = FloatArray(totalSamples)
        val fadeSamples = (sampleRate * 0.015f).roundToInt().coerceAtLeast(24)

        for (i in 0 until totalSamples) {
            val t = i.toDouble() / sampleRate.toDouble()
            val freq = if (i < totalSamples / 2) 520.0 else 780.0
            val env = when {
                i < fadeSamples -> i.toDouble() / fadeSamples.toDouble()
                i > totalSamples - fadeSamples -> (totalSamples - i).toDouble() / fadeSamples.toDouble()
                else -> 1.0
            }
            buffer[i] = (0.80 * env * sin(2.0 * PI * freq * t)).toFloat()
        }
        return buffer
    }

    fun computePeakAmplitude(samples: FloatArray): Float {
        var peak = 0f
        for (s in samples) {
            val a = abs(s)
            if (a > peak) peak = a
        }
        return peak
    }

    fun computeCalibrationProfile(samples: FloatArray): CalibrationProfile {
        if (samples.isEmpty()) return CalibrationProfile()
        var sum = 0.0
        for (s in samples) sum += s
        val dc = (sum / samples.size).toFloat()

        var sumSq = 0.0
        var maxPeak = 0f
        for (s in samples) {
            val c = (s - dc).coerceIn(-1f, 1f)
            sumSq += (c * c).toDouble()
            val a = abs(c)
            if (a > maxPeak) maxPeak = a
        }
        val rms = sqrt(sumSq / samples.size).toFloat()
        val db = if (rms > 1e-6f) (20.0 * log10(rms.toDouble())).toFloat().coerceIn(-60f, 0f) else -60f

        return CalibrationProfile(
            dcOffset = dc,
            noiseFloorPeak = max(maxPeak, 0.004f),
            noiseFloorDb = db,
            isCalibrated = true
        )
    }

    /**
     * Normalized Cross-Correlation (NCC) between captured microphone audio [centeredSignal] and
     * the Transmitter's positive reference impulse [referenceTemplate].
     *
     * Searches across all time lags `τ` to compensate for acoustic propagation delay (speaker-mic
     * distance) and hardware latency, cleanly distinguishing true 180-degree polarity inversion
     * (negative correlation peak) from mere time delay (positive correlation peak at shifted lag).
     */
    fun computeNormalizedCrossCorrelation(
        centeredSignal: FloatArray,
        referenceTemplate: FloatArray,
        energyGate: Float
    ): CrossCorrelationMatch {
        // Use the high-SNR ~10 ms signature core of the reference impulse for robust matching across
        // both full-range speakers and bass-limited phone speakers
        val refLen = min(referenceTemplate.size, (referenceTemplate.size * 0.58f).roundToInt())
            .coerceAtLeast(32)
        if (centeredSignal.size <= refLen) {
            return CrossCorrelationMatch(0f, 0f, 0, 0f, 0f)
        }

        var refEnergy = 0.0
        for (k in 0 until refLen) {
            val r = referenceTemplate[k].toDouble()
            refEnergy += r * r
        }
        val refNorm = sqrt(refEnergy)
        if (refNorm < 1e-9) return CrossCorrelationMatch(0f, 0f, 0, 0f, 0f)

        // Prefix sum of squares for O(1) window energy lookup
        val prefixSq = DoubleArray(centeredSignal.size + 1)
        for (i in centeredSignal.indices) {
            val v = centeredSignal[i].toDouble()
            prefixSq[i + 1] = prefixSq[i] + (v * v)
        }

        val minWindowEnergy = (energyGate * energyGate * 12f).toDouble()
        val maxLag = centeredSignal.size - refLen

        var bestPos = 0f
        var bestPosLag = 0
        var bestNeg = 0f
        var bestNegLag = 0

        fun evalNccAtLag(lag: Int): Float {
            val winEnergy = prefixSq[lag + refLen] - prefixSq[lag]
            if (winEnergy < minWindowEnergy) return 0f
            val winNorm = sqrt(winEnergy)
            var dot = 0.0
            for (k in 0 until refLen) {
                dot += centeredSignal[lag + k].toDouble() * referenceTemplate[k].toDouble()
            }
            return (dot / (winNorm * refNorm)).toFloat().coerceIn(-1f, 1f)
        }

        // Coarse pass (stride 2) over active energy windows, then exact sample refinement
        var lag = 0
        while (lag <= maxLag) {
            val winEnergy = prefixSq[lag + refLen] - prefixSq[lag]
            if (winEnergy >= minWindowEnergy) {
                val ncc = evalNccAtLag(lag)
                if (ncc > bestPos) {
                    bestPos = ncc
                    bestPosLag = lag
                }
                if (-ncc > bestNeg) {
                    bestNeg = -ncc
                    bestNegLag = lag
                }
            }
            lag += 2
        }

        // Refine ±3 samples around both peak positive and peak negative lags
        for (center in listOf(bestPosLag, bestNegLag)) {
            val from = max(0, center - 3)
            val to = min(maxLag, center + 3)
            for (fineLag in from..to) {
                val ncc = evalNccAtLag(fineLag)
                if (ncc > bestPos) {
                    bestPos = ncc
                    bestPosLag = fineLag
                }
                if (-ncc > bestNeg) {
                    bestNeg = -ncc
                    bestNegLag = fineLag
                }
            }
        }

        val bestLag = if (bestPos >= bestNeg) bestPosLag else bestNegLag
        val signedBest = if (bestPos >= bestNeg) bestPos else -bestNeg
        val dominance = abs(bestPos - bestNeg) / (bestPos + bestNeg + 1e-6f)

        return CrossCorrelationMatch(
            bestPositiveScore = bestPos,
            bestNegativeScore = bestNeg,
            bestLagSamples = bestLag,
            signedBestScore = signedBest,
            polarityDominance = dominance
        )
    }

    private fun symmetricBoxLowPass(signal: FloatArray, halfWindow: Int): FloatArray {
        if (signal.isEmpty() || halfWindow <= 0) return signal.copyOf()
        fun singlePass(input: FloatArray, hw: Int): FloatArray {
            val out = FloatArray(input.size)
            val prefix = DoubleArray(input.size + 1)
            for (i in input.indices) {
                prefix[i + 1] = prefix[i] + input[i]
            }
            val fullCount = (2 * hw + 1).toDouble()
            for (i in input.indices) {
                val start = max(0, i - hw)
                val end = min(input.lastIndex, i + hw)
                out[i] = ((prefix[end + 1] - prefix[start]) / fullCount).toFloat()
            }
            return out
        }
        val subWin = max(1, (halfWindow * 0.7f).roundToInt())
        return singlePass(singlePass(signal, subWin), subWin)
    }

    fun analyzeCrossoverResponse(
        centeredFrame: FloatArray,
        sampleRate: Int,
        onsetIndex: Int,
        noiseThreshold: Float
    ): CrossoverResponse {
        val preSamples = ((sampleRate * 0.002f).roundToInt()).coerceAtLeast(16)
        val postSamples = ((sampleRate * 0.014f).roundToInt()).coerceAtLeast(64)
        val winStart = max(0, onsetIndex - preSamples)
        val winEnd = min(centeredFrame.size, onsetIndex + postSamples)
        if (winEnd - winStart < 32) return CrossoverResponse()

        val window = centeredFrame.copyOfRange(winStart, winEnd)

        val lowHalfWin = (sampleRate / 900).coerceAtLeast(12)
        val midHighHalfWin = (sampleRate / 5000).coerceAtLeast(3)

        val lowBand = symmetricBoxLowPass(window, lowHalfWin)
        val upToMid = symmetricBoxLowPass(window, midHighHalfWin)
        val midBand = FloatArray(window.size) { i -> upToMid[i] - lowBand[i] }
        val highBand = FloatArray(window.size) { i -> window[i] - upToMid[i] }

        val onsetInWindow = onsetIndex - winStart
        val searchStart = max(0, onsetInWindow - ((sampleRate * 0.0005f).roundToInt()).coerceAtLeast(4))
        val searchEnd = min(window.size, onsetInWindow + ((sampleRate * 0.0035f).roundToInt()).coerceAtLeast(24))

        var apexIdx = onsetInWindow.coerceIn(0, window.lastIndex)
        var apexAbs = 0f
        for (i in searchStart until searchEnd) {
            val a = abs(window[i])
            if (a > apexAbs) {
                apexAbs = a
                apexIdx = i
            }
        }

        val halfEval = ((sampleRate * 0.0009f).roundToInt()).coerceAtLeast(8)
        val evalStart = max(0, apexIdx - halfEval)
        val evalEnd = min(window.size, apexIdx + halfEval + 1)
        val bandFloor = max(noiseThreshold * 0.40f, 0.010f)

        fun evaluateBand(label: String, bandSamples: FloatArray): BandImpulseStatus {
            var pPeak = 0f
            var nPeak = 0f
            for (i in evalStart until evalEnd) {
                val v = bandSamples[i]
                if (v > pPeak) pPeak = v
                if (-v > nPeak) nPeak = -v
            }
            val peak = max(pPeak, nPeak)
            if (peak < bandFloor) {
                return BandImpulseStatus(label, isPresent = false, DetectedPolarity.UNKNOWN, peak)
            }
            val bal = (pPeak - nPeak) / (pPeak + nPeak + 1e-6f)
            val pol = when {
                bal > 0.14f -> DetectedPolarity.POSITIVE
                bal < -0.14f -> DetectedPolarity.NEGATIVE
                else -> DetectedPolarity.UNKNOWN
            }
            return BandImpulseStatus(label, isPresent = true, pol, peak)
        }

        val lowStatus = evaluateBand("LOW", lowBand)
        val midStatus = evaluateBand("MID", midBand)
        val highStatus = evaluateBand("HIGH", highBand)

        val activePolarities = listOf(lowStatus, midStatus, highStatus)
            .filter { it.isPresent && it.polarity != DetectedPolarity.UNKNOWN }
            .map { it.polarity }

        val summary = when {
            activePolarities.isEmpty() -> "Respons pita driver belum terdeteksi"
            activePolarities.distinct().size == 1 -> {
                val activeNames = listOf(lowStatus, midStatus, highStatus)
                    .filter { it.isPresent }
                    .joinToString("/") { it.bandLabel }
                "Crossover selaras pada pita $activeNames"
            }
            else -> "Peringatan: polaritas antar pita crossover berbeda!"
        }

        return CrossoverResponse(
            lowBand = lowStatus,
            midBand = midStatus,
            highBand = highStatus,
            summaryNote = summary
        )
    }

    /**
     * Full polarity analyzer combining:
     * 1. DC removal & ambient calibration noise gate
     * 2. Normalized Cross-Correlation against Transmitter's reference impulse across all time lags
     * 3. Multi-band crossover coherence verification
     *
     * Strictly returns [DetectedPolarity.UNKNOWN] whenever correlation, SNR, or asymmetry is
     * inconclusive — never decides polarity from raw amplitude alone.
     */
    fun analyzePolarityFrame(
        rawSamples: FloatArray,
        sampleRate: Int = DEFAULT_SAMPLE_RATE,
        targetFilter: PolaritySelection = PolaritySelection.BOTH,
        calibration: CalibrationProfile = CalibrationProfile(),
        referenceTemplate: FloatArray = synthesizeBroadbandImpulse(sampleRate, polarityPositive = true)
    ): PolarityAnalysisResult {
        if (rawSamples.isEmpty()) {
            return PolarityAnalysisResult(
                polarity = DetectedPolarity.UNKNOWN,
                qualityPercent = 0,
                confidencePercent = 0,
                crossCorrelationScore = 0f,
                arrivalLagMs = null,
                rms = 0f,
                dbfs = -60f,
                normalizedLevel = 0f,
                positivePeak = 0f,
                negativePeak = 0f,
                crossoverResponse = CrossoverResponse(),
                detailMessage = "Tidak ada data audio"
            )
        }

        var sum = 0.0
        for (s in rawSamples) sum += s
        val frameMean = (sum / rawSamples.size).toFloat()
        val effectiveDc = if (calibration.isCalibrated) {
            0.5f * frameMean + 0.5f * calibration.dcOffset
        } else {
            frameMean
        }

        val centered = FloatArray(rawSamples.size)
        var sumSq = 0.0
        var posPeak = 0f
        var negPeak = 0f

        for (i in rawSamples.indices) {
            val v = (rawSamples[i] - effectiveDc).coerceIn(-1f, 1f)
            centered[i] = v
            sumSq += (v * v).toDouble()
            if (v > posPeak) posPeak = v
            if (-v > negPeak) negPeak = -v
        }

        val rms = sqrt(sumSq / centered.size).toFloat()
        val overallPeak = max(posPeak, negPeak)
        val dbfs = if (rms > 1e-6f) (20.0 * log10(rms.toDouble())).toFloat().coerceIn(-60f, 0f) else -60f
        val normalizedLevel = ((dbfs + 60f) / 60f).coerceIn(0f, 1f)

        val calibratedGate = if (calibration.isCalibrated) {
            max(MIN_ANALYSIS_PEAK, calibration.noiseFloorPeak * 2.2f)
        } else {
            MIN_ANALYSIS_PEAK
        }

        if (overallPeak < calibratedGate) {
            return PolarityAnalysisResult(
                polarity = DetectedPolarity.UNKNOWN,
                qualityPercent = 0,
                confidencePercent = 0,
                crossCorrelationScore = 0f,
                arrivalLagMs = null,
                rms = rms,
                dbfs = dbfs,
                normalizedLevel = normalizedLevel,
                positivePeak = posPeak,
                negativePeak = negPeak,
                crossoverResponse = CrossoverResponse(),
                detailMessage = "Sinyal terlalu lemah (${dbfs.roundToInt()} dBFS)"
            )
        }

        val absValues = FloatArray(centered.size) { abs(centered[it]) }
        absValues.sort()
        val medianNoise = max(absValues[absValues.size / 2], 0.002f)
        val snrRatio = overallPeak / medianNoise

        if (snrRatio < MIN_SNR_RATIO) {
            return PolarityAnalysisResult(
                polarity = DetectedPolarity.UNKNOWN,
                qualityPercent = ((snrRatio / MIN_SNR_RATIO) * 20f).roundToInt().coerceIn(0, 25),
                confidencePercent = 10,
                crossCorrelationScore = 0f,
                arrivalLagMs = null,
                rms = rms,
                dbfs = dbfs,
                normalizedLevel = normalizedLevel,
                positivePeak = posPeak,
                negativePeak = negPeak,
                crossoverResponse = CrossoverResponse(),
                detailMessage = "Noise dominan / sinyal belum meyakinkan"
            )
        }

        // Cross-correlate captured frame against Transmitter's positive impulse reference across all lags
        val corr = computeNormalizedCrossCorrelation(
            centeredSignal = centered,
            referenceTemplate = referenceTemplate,
            energyGate = calibratedGate
        )
        val absBestCorr = abs(corr.signedBestScore)
        val arrivalLagMs = (corr.bestLagSamples * 1000f) / sampleRate.toFloat()

        // Analyze crossover around the matched correlation lag (or amplitude onset fallback)
        val crossoverAnchor = if (absBestCorr >= 0.25f) {
            corr.bestLagSamples
        } else {
            val triggerThreshold = max(medianNoise * 3.0f, overallPeak * 0.36f).coerceAtLeast(calibratedGate)
            centered.indexOfFirst { abs(it) >= triggerThreshold }.coerceAtLeast(0)
        }

        val crossover = analyzeCrossoverResponse(
            centeredFrame = centered,
            sampleRate = sampleRate,
            onsetIndex = crossoverAnchor,
            noiseThreshold = calibratedGate
        )

        // Reject symmetric waveforms (sine/square waves) and random noise where correlation dominance is weak
        if (absBestCorr < MIN_CORR_THRESHOLD || corr.polarityDominance < MIN_CORR_DOMINANCE) {
            val lowConf = ((absBestCorr / MIN_CORR_THRESHOLD) * 28f).roundToInt().coerceIn(5, 38)
            return PolarityAnalysisResult(
                polarity = DetectedPolarity.UNKNOWN,
                qualityPercent = lowConf,
                confidencePercent = lowConf,
                crossCorrelationScore = corr.signedBestScore,
                arrivalLagMs = null,
                rms = rms,
                dbfs = dbfs,
                normalizedLevel = normalizedLevel,
                positivePeak = posPeak,
                negativePeak = negPeak,
                crossoverResponse = crossover,
                detailMessage = "Korelasi silang tidak meyakinkan (r=${String.format(java.util.Locale.US, "%.2f", corr.signedBestScore)})"
            )
        }

        val rawPolarity = if (corr.signedBestScore >= 0f) DetectedPolarity.POSITIVE else DetectedPolarity.NEGATIVE

        val activeBands = listOf(crossover.lowBand, crossover.midBand, crossover.highBand)
            .filter { it.isPresent && it.polarity != DetectedPolarity.UNKNOWN }
        val crossoverAligned = activeBands.isNotEmpty() && activeBands.all { it.polarity == rawPolarity }

        val corrScore = ((absBestCorr - MIN_CORR_THRESHOLD) / (0.95f - MIN_CORR_THRESHOLD)).coerceIn(0f, 1f) * 45f
        val domScore = ((corr.polarityDominance - MIN_CORR_DOMINANCE) / 0.45f).coerceIn(0f, 1f) * 25f
        val snrScore = ((snrRatio - MIN_SNR_RATIO) / 6f).coerceIn(0f, 1f) * 20f
        val crossoverBonus = if (crossoverAligned) 10f else 0f

        val confidencePercent = (corrScore + domScore + snrScore + crossoverBonus).roundToInt().coerceIn(45, 100)

        val statusDetail = when (targetFilter) {
            PolaritySelection.BOTH -> {
                if (rawPolarity == DetectedPolarity.POSITIVE) {
                    "Korelasi cocok POSITIVE (+) • r=${String.format(java.util.Locale.US, "+%.2f", absBestCorr)}"
                } else {
                    "Korelasi cocok NEGATIVE (-) • r=${String.format(java.util.Locale.US, "-%.2f", absBestCorr)}"
                }
            }
            PolaritySelection.POSITIVE -> {
                if (rawPolarity == DetectedPolarity.POSITIVE) {
                    "Sesuai referensi POSITIVE (+) • r=${String.format(java.util.Locale.US, "+%.2f", absBestCorr)}"
                } else {
                    "Terbalik NEGATIVE (-) • r=${String.format(java.util.Locale.US, "-%.2f", absBestCorr)}"
                }
            }
            PolaritySelection.NEGATIVE -> {
                if (rawPolarity == DetectedPolarity.NEGATIVE) {
                    "Sesuai referensi NEGATIVE (-) • r=${String.format(java.util.Locale.US, "-%.2f", absBestCorr)}"
                } else {
                    "Terbalik POSITIVE (+) • r=${String.format(java.util.Locale.US, "+%.2f", absBestCorr)}"
                }
            }
        }

        return PolarityAnalysisResult(
            polarity = rawPolarity,
            qualityPercent = confidencePercent,
            confidencePercent = confidencePercent,
            crossCorrelationScore = corr.signedBestScore,
            arrivalLagMs = arrivalLagMs,
            rms = rms,
            dbfs = dbfs,
            normalizedLevel = normalizedLevel,
            positivePeak = posPeak,
            negativePeak = negPeak,
            crossoverResponse = crossover,
            detailMessage = statusDetail
        )
    }
}
