package com.example.audio

enum class PolaritySelection(val shortLabel: String, val symbol: String) {
    POSITIVE("Positive (+)", "+"),
    NEGATIVE("Negative (-)", "-"),
    BOTH("Both (+ / -)", "±")
}

enum class DetectedPolarity {
    POSITIVE,
    NEGATIVE,
    UNKNOWN
}

enum class AudioOutputRoute(val label: String) {
    SPEAKER("Speaker"),
    HEADPHONE("Headphone / Kabel"),
    BLUETOOTH("Bluetooth Audio"),
    AUTO("Otomatis")
}

enum class OutputRoutePreference(val label: String) {
    AUTO("Otomatis"),
    SPEAKER("Paksa Speaker")
}

data class BandImpulseStatus(
    val bandLabel: String,
    val isPresent: Boolean,
    val polarity: DetectedPolarity,
    val peakLevel: Float
)

data class CrossoverResponse(
    val lowBand: BandImpulseStatus = BandImpulseStatus("LOW", false, DetectedPolarity.UNKNOWN, 0f),
    val midBand: BandImpulseStatus = BandImpulseStatus("MID", false, DetectedPolarity.UNKNOWN, 0f),
    val highBand: BandImpulseStatus = BandImpulseStatus("HIGH", false, DetectedPolarity.UNKNOWN, 0f),
    val summaryNote: String = "Menunggu respons driver speaker..."
)

data class TransmitterState(
    val isRunning: Boolean = false,
    val isAudioActive: Boolean = false,
    val isTestingSound: Boolean = false,
    val testSoundStatus: String? = null,
    val sampleRateHz: Int = 48000,
    val audioEngineStatus: String = "SIAP • BROADBAND",
    val polarityMode: PolaritySelection = PolaritySelection.POSITIVE,
    val activePolarity: DetectedPolarity = DetectedPolarity.POSITIVE,
    val volume: Float = 0.85f,
    val outputRoute: AudioOutputRoute = AudioOutputRoute.AUTO,
    val outputPreference: OutputRoutePreference = OutputRoutePreference.AUTO,
    val isImpulseFiring: Boolean = false,
    val impulseCount: Int = 0,
    val lastImpulseTimestampLabel: String = "--",
    val lastBufferPeak: Float = 0f,
    val playbackHeadFrames: Long = 0L,
    val deviceMediaVolume: Int = 0,
    val deviceMediaMaxVolume: Int = 15,
    val isDeviceMediaMuted: Boolean = false,
    val errorMessage: String? = null
)

data class ReceiverState(
    val isListening: Boolean = false,
    val hasMicPermission: Boolean = false,
    val targetFilter: PolaritySelection = PolaritySelection.BOTH,
    val detectedPolarity: DetectedPolarity = DetectedPolarity.UNKNOWN,
    val statusDetail: String = "Menunggu impuls speaker...",
    val signalLevelNormalized: Float = 0f,
    val signalLevelDb: Float = -60f,
    val detectionQualityPercent: Int = 0,
    val confidencePercent: Int = 0,
    val crossCorrelationScore: Float = 0f,
    val estimatedDelayMs: Long? = null,
    val positivePeak: Float = 0f,
    val negativePeak: Float = 0f,
    val isCalibrating: Boolean = false,
    val isCalibrated: Boolean = false,
    val calibratedNoiseDb: Float = -55f,
    val crossoverResponse: CrossoverResponse = CrossoverResponse(),
    val errorMessage: String? = null
)
