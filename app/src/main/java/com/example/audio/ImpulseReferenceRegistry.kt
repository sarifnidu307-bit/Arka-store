package com.example.audio

import android.os.SystemClock

data class ImpulseReferenceRecord(
    val sequenceNumber: Int,
    val elapsedRealtimeMs: Long,
    val polarity: DetectedPolarity,
    val sampleRateHz: Int
)

/**
 * Thread-safe shared reference registry linking Transmitter impulse emissions and Receiver
 * cross-correlation verification. Works seamlessly on a single device (tracking exact TX->RX
 * delay) while Receiver remains fully capable of standalone cross-correlation when Transmitter
 * runs on a separate device.
 */
object ImpulseReferenceRegistry {
    @Volatile
    var lastRecord: ImpulseReferenceRecord? = null
        private set

    fun recordImpulse(sequenceNumber: Int, polarity: DetectedPolarity, sampleRateHz: Int): Long {
        val now = SystemClock.elapsedRealtime()
        lastRecord = ImpulseReferenceRecord(
            sequenceNumber = sequenceNumber,
            elapsedRealtimeMs = now,
            polarity = polarity,
            sampleRateHz = sampleRateHz
        )
        return now
    }

    fun clear() {
        lastRecord = null
    }
}
