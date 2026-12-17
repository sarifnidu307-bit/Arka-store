package com.example.audio

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.SystemClock
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class ReceiverEngine(context: Context) {
    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _state = MutableStateFlow(
        ReceiverState(hasMicPermission = checkPermission())
    )
    val state: StateFlow<ReceiverState> = _state.asStateFlow()

    @Volatile
    private var currentFilter: PolaritySelection = PolaritySelection.BOTH

    @Volatile
    private var calibrationProfile: CalibrationProfile = CalibrationProfile()

    @Volatile
    private var calibrationRequested: Boolean = false

    private var recordJob: Job? = null
    private var calibrateJob: Job? = null

    fun refreshPermission(): Boolean {
        val granted = checkPermission()
        _state.update { it.copy(hasMicPermission = granted) }
        return granted
    }

    fun setTargetFilter(filter: PolaritySelection) {
        currentFilter = filter
        _state.update { it.copy(targetFilter = filter) }
    }

    /**
     * Captures ~550 ms of ambient audio to calibrate room DC offset and noise floor.
     * If receiver is already listening, performs calibration inline; otherwise runs a short
     * dedicated AudioRecord capture and stops cleanly.
     */
    @SuppressLint("MissingPermission")
    fun calibrate() {
        if (!refreshPermission()) {
            _state.update {
                it.copy(
                    isCalibrating = false,
                    errorMessage = "Izin mikrofon diperlukan untuk kalibrasi ruangan."
                )
            }
            return
        }

        if (recordJob?.isActive == true) {
            calibrationRequested = true
            _state.update {
                it.copy(
                    isCalibrating = true,
                    statusDetail = "Mengkalibrasi noise lantai ruangan..."
                )
            }
            return
        }

        if (calibrateJob?.isActive == true) return
        _state.update {
            it.copy(
                isCalibrating = true,
                errorMessage = null,
                statusDetail = "Mengkalibrasi noise lantai ruangan..."
            )
        }

        calibrateJob = scope.launch {
            val sampleRate = PulseWaveformMath.DEFAULT_SAMPLE_RATE
            val minBuffer = AudioRecord.getMinBufferSize(
                sampleRate,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT
            )
            if (minBuffer <= 0) {
                _state.update {
                    it.copy(
                        isCalibrating = false,
                        errorMessage = "Kalibrasi gagal: format perekaman tidak didukung."
                    )
                }
                return@launch
            }

            val calSamplesTarget = sampleRate / 2 // ~500 ms
            val recorder = createBestAudioRecord(sampleRate, maxOf(minBuffer, 4096))
            if (recorder == null) {
                _state.update {
                    it.copy(
                        isCalibrating = false,
                        errorMessage = "Kalibrasi gagal: mikrofon tidak dapat diakses."
                    )
                }
                return@launch
            }

            try {
                recorder.startRecording()
                val captured = FloatArray(calSamplesTarget)
                val shortChunk = ShortArray(1024)
                var filled = 0
                while (isActive && filled < calSamplesTarget) {
                    val count = recorder.read(shortChunk, 0, minOf(shortChunk.size, calSamplesTarget - filled))
                    if (count <= 0) break
                    for (i in 0 until count) {
                        captured[filled + i] = shortChunk[i].toFloat() / 32768f
                    }
                    filled += count
                }
                if (filled >= 512) {
                    val profile = PulseWaveformMath.computeCalibrationProfile(captured.copyOf(filled))
                    calibrationProfile = profile
                    _state.update {
                        it.copy(
                            isCalibrating = false,
                            isCalibrated = true,
                            calibratedNoiseDb = profile.noiseFloorDb,
                            statusDetail = "Kalibrasi selesai (Noise: ${profile.noiseFloorDb.toInt()} dBFS)"
                        )
                    }
                } else {
                    _state.update {
                        it.copy(
                            isCalibrating = false,
                            errorMessage = "Kalibrasi tidak menerima sampel audio yang cukup."
                        )
                    }
                }
            } catch (e: Exception) {
                _state.update {
                    it.copy(
                        isCalibrating = false,
                        errorMessage = "Error kalibrasi: ${e.localizedMessage ?: "Error"}"
                    )
                }
            } finally {
                runCatching {
                    if (recorder.recordingState == AudioRecord.RECORDSTATE_RECORDING) recorder.stop()
                }
                recorder.release()
            }
        }
    }

    @SuppressLint("MissingPermission")
    fun start() {
        if (!refreshPermission()) {
            _state.update {
                it.copy(
                    isListening = false,
                    detectedPolarity = DetectedPolarity.UNKNOWN,
                    errorMessage = "Izin mikrofon belum diberikan."
                )
            }
            return
        }
        calibrateJob?.cancel()
        calibrateJob = null
        if (recordJob?.isActive == true) return

        _state.update { it.copy(errorMessage = null, isCalibrating = false) }

        recordJob = scope.launch {
            val sampleRate = PulseWaveformMath.DEFAULT_SAMPLE_RATE
            val frameSize = 2048
            val minBuffer = AudioRecord.getMinBufferSize(
                sampleRate,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT
            )

            if (minBuffer <= 0) {
                _state.update {
                    it.copy(
                        isListening = false,
                        detectedPolarity = DetectedPolarity.UNKNOWN,
                        errorMessage = "Perangkat tidak mendukung perekaman audio 44.1 kHz."
                    )
                }
                return@launch
            }

            val bufferBytes = maxOf(minBuffer, frameSize * 2 * 4)
            val recorder = createBestAudioRecord(sampleRate, bufferBytes)
            if (recorder == null) {
                _state.update {
                    it.copy(
                        isListening = false,
                        detectedPolarity = DetectedPolarity.UNKNOWN,
                        errorMessage = "Gagal mengakses mikrofon. Pastikan mikrofon tidak sedang digunakan aplikasi lain."
                    )
                }
                return@launch
            }

            try {
                recorder.startRecording()
                if (recorder.recordingState != AudioRecord.RECORDSTATE_RECORDING) {
                    _state.update {
                        it.copy(
                            isListening = false,
                            detectedPolarity = DetectedPolarity.UNKNOWN,
                            errorMessage = "Mikrofon gagal memulai perekaman."
                        )
                    }
                    recorder.release()
                    return@launch
                }

                _state.update {
                    it.copy(
                        isListening = true,
                        detectedPolarity = DetectedPolarity.UNKNOWN,
                        statusDetail = "Mendengarkan respons impuls speaker...",
                        errorMessage = null
                    )
                }

                val hopSize = 1024
                val shortBuf = ShortArray(hopSize)
                val slidingBuffer = FloatArray(frameSize)
                val referenceTemplate = PulseWaveformMath.synthesizeBroadbandImpulse(
                    sampleRate = sampleRate,
                    polarityPositive = true,
                    impulseDurationMs = 18f
                )

                var lastValidPolarity = DetectedPolarity.UNKNOWN
                var lastValidTimestampMs = 0L
                var lastValidQuality = 0
                var lastValidConfidence = 0
                var lastValidCorrelation = 0f
                var lastValidDelayMs: Long? = null
                var lastValidDetail = "Menunggu impuls speaker..."
                var lastValidCrossover = CrossoverResponse()
                val holdDurationMs = 950L

                val calibrationAccumulator = ArrayList<Float>(sampleRate / 2)

                while (isActive) {
                    val readCount = recorder.read(shortBuf, 0, hopSize)
                    if (readCount < 0) {
                        _state.update {
                            it.copy(
                                isListening = false,
                                detectedPolarity = DetectedPolarity.UNKNOWN,
                                errorMessage = "Kegagalan pembacaan mikrofon (kode $readCount)."
                            )
                        }
                        break
                    }
                    if (readCount == 0) continue

                    val shiftCount = readCount.coerceAtMost(frameSize)
                    if (shiftCount < frameSize) {
                        System.arraycopy(slidingBuffer, shiftCount, slidingBuffer, 0, frameSize - shiftCount)
                    }
                    val writeOffset = frameSize - shiftCount
                    for (i in 0 until shiftCount) {
                        slidingBuffer[writeOffset + i] = shortBuf[readCount - shiftCount + i].toFloat() / 32768f
                    }

                    if (calibrationRequested) {
                        for (i in 0 until readCount) {
                            if (calibrationAccumulator.size < sampleRate / 2) {
                                calibrationAccumulator.add(shortBuf[i].toFloat() / 32768f)
                            }
                        }
                        if (calibrationAccumulator.size >= sampleRate / 2) {
                            val profile = PulseWaveformMath.computeCalibrationProfile(
                                calibrationAccumulator.toFloatArray()
                            )
                            calibrationProfile = profile
                            calibrationAccumulator.clear()
                            calibrationRequested = false
                            _state.update {
                                it.copy(
                                    isCalibrating = false,
                                    isCalibrated = true,
                                    calibratedNoiseDb = profile.noiseFloorDb,
                                    statusDetail = "Kalibrasi selesai (Noise: ${profile.noiseFloorDb.toInt()} dBFS)"
                                )
                            }
                        }
                        continue
                    }

                    val result = PulseWaveformMath.analyzePolarityFrame(
                        rawSamples = slidingBuffer,
                        sampleRate = sampleRate,
                        targetFilter = currentFilter,
                        calibration = calibrationProfile,
                        referenceTemplate = referenceTemplate
                    )

                    val now = SystemClock.elapsedRealtime()
                    val txRecord = ImpulseReferenceRegistry.lastRecord
                    val measuredDelayMs = if (result.polarity != DetectedPolarity.UNKNOWN && txRecord != null) {
                        val diff = now - txRecord.elapsedRealtimeMs
                        if (diff in 0L..900L) diff else null
                    } else {
                        null
                    }

                    val displayedPolarity: DetectedPolarity
                    val displayedQuality: Int
                    val displayedConfidence: Int
                    val displayedCorr: Float
                    val displayedDelayMs: Long?
                    val displayedDetail: String
                    val displayedCrossover: CrossoverResponse

                    if (result.polarity != DetectedPolarity.UNKNOWN) {
                        lastValidPolarity = result.polarity
                        lastValidTimestampMs = now
                        lastValidQuality = result.qualityPercent
                        lastValidConfidence = result.confidencePercent
                        lastValidCorrelation = result.crossCorrelationScore
                        lastValidDelayMs = measuredDelayMs
                        lastValidDetail = result.detailMessage
                        lastValidCrossover = result.crossoverResponse

                        displayedPolarity = result.polarity
                        displayedQuality = result.qualityPercent
                        displayedConfidence = result.confidencePercent
                        displayedCorr = result.crossCorrelationScore
                        displayedDelayMs = measuredDelayMs
                        displayedDetail = result.detailMessage
                        displayedCrossover = result.crossoverResponse
                    } else if (
                        lastValidPolarity != DetectedPolarity.UNKNOWN &&
                        (now - lastValidTimestampMs) <= holdDurationMs
                    ) {
                        displayedPolarity = lastValidPolarity
                        displayedQuality = lastValidQuality
                        displayedConfidence = lastValidConfidence
                        displayedCorr = lastValidCorrelation
                        displayedDelayMs = lastValidDelayMs
                        displayedDetail = lastValidDetail
                        displayedCrossover = lastValidCrossover
                    } else {
                        lastValidPolarity = DetectedPolarity.UNKNOWN
                        displayedPolarity = DetectedPolarity.UNKNOWN
                        displayedQuality = result.qualityPercent
                        displayedConfidence = result.confidencePercent
                        displayedCorr = result.crossCorrelationScore
                        displayedDelayMs = null
                        displayedDetail = result.detailMessage
                        displayedCrossover = result.crossoverResponse
                    }

                    _state.update {
                        it.copy(
                            isListening = true,
                            detectedPolarity = displayedPolarity,
                            statusDetail = displayedDetail,
                            signalLevelNormalized = result.normalizedLevel,
                            signalLevelDb = result.dbfs,
                            detectionQualityPercent = displayedQuality,
                            confidencePercent = displayedConfidence,
                            crossCorrelationScore = displayedCorr,
                            estimatedDelayMs = displayedDelayMs,
                            positivePeak = result.positivePeak,
                            negativePeak = result.negativePeak,
                            crossoverResponse = displayedCrossover
                        )
                    }
                }
            } catch (e: SecurityException) {
                _state.update {
                    it.copy(
                        isListening = false,
                        hasMicPermission = false,
                        detectedPolarity = DetectedPolarity.UNKNOWN,
                        errorMessage = "Izin mikrofon dicabut oleh sistem."
                    )
                }
            } catch (e: Exception) {
                _state.update {
                    it.copy(
                        isListening = false,
                        detectedPolarity = DetectedPolarity.UNKNOWN,
                        errorMessage = "Kesalahan perangkat mikrofon: ${e.localizedMessage ?: "Error"}"
                    )
                }
            } finally {
                runCatching {
                    if (recorder.recordingState == AudioRecord.RECORDSTATE_RECORDING) {
                        recorder.stop()
                    }
                }
                recorder.release()
                _state.update {
                    it.copy(
                        isListening = false,
                        isCalibrating = false,
                        detectedPolarity = DetectedPolarity.UNKNOWN,
                        signalLevelNormalized = 0f,
                        signalLevelDb = -60f,
                        detectionQualityPercent = 0,
                        confidencePercent = 0,
                        crossCorrelationScore = 0f,
                        estimatedDelayMs = null,
                        crossoverResponse = CrossoverResponse()
                    )
                }
            }
        }
    }

    fun stop() {
        recordJob?.cancel()
        recordJob = null
        calibrateJob?.cancel()
        calibrateJob = null
        calibrationRequested = false
        _state.update {
            it.copy(
                isListening = false,
                isCalibrating = false,
                detectedPolarity = DetectedPolarity.UNKNOWN,
                statusDetail = "Analyzer dalam posisi standby",
                signalLevelNormalized = 0f,
                signalLevelDb = -60f,
                detectionQualityPercent = 0,
                confidencePercent = 0,
                crossCorrelationScore = 0f,
                estimatedDelayMs = null,
                crossoverResponse = CrossoverResponse()
            )
        }
    }

    fun release() {
        stop()
        scope.cancel()
    }

    private fun checkPermission(): Boolean {
        return ContextCompat.checkSelfPermission(
            appContext,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
    }

    @SuppressLint("MissingPermission")
    private fun createBestAudioRecord(sampleRate: Int, bufferBytes: Int): AudioRecord? {
        val sources = listOf(
            MediaRecorder.AudioSource.UNPROCESSED,
            MediaRecorder.AudioSource.MIC
        )
        for (source in sources) {
            val candidate = runCatching {
                AudioRecord(
                    source,
                    sampleRate,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT,
                    bufferBytes
                )
            }.getOrNull()

            if (candidate != null && candidate.state == AudioRecord.STATE_INITIALIZED) {
                return candidate
            }
            candidate?.release()
        }
        return null
    }
}
