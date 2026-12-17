package com.example.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioFocusRequest
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.os.Build
import android.os.Handler
import android.os.Looper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

class TransmitterEngine(context: Context) {
    private val appContext = context.applicationContext
    private val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private val nativeSampleRate: Int = runCatching {
        AudioTrack.getNativeOutputSampleRate(AudioManager.STREAM_MUSIC)
    }.getOrDefault(PulseWaveformMath.DEFAULT_SAMPLE_RATE).coerceIn(44100, 96000)

    private val _state = MutableStateFlow(
        TransmitterState(
            sampleRateHz = nativeSampleRate,
            audioEngineStatus = "SIAP • BROADBAND ${formatKhz(nativeSampleRate)}"
        )
    )
    val state: StateFlow<TransmitterState> = _state.asStateFlow()

    @Volatile
    private var currentPolarityMode: PolaritySelection = PolaritySelection.POSITIVE

    @Volatile
    private var currentVolume: Float = 0.85f

    @Volatile
    private var currentOutputPreference: OutputRoutePreference = OutputRoutePreference.AUTO

    private var playJob: Job? = null
    private var testSoundJob: Job? = null
    private var activeTrack: AudioTrack? = null
    private var audioFocusRequest: AudioFocusRequest? = null

    private val positiveImpulseTemplate: FloatArray =
        PulseWaveformMath.synthesizeBroadbandImpulse(
            sampleRate = nativeSampleRate,
            polarityPositive = true,
            impulseDurationMs = 18f
        )

    private val negativeImpulseTemplate: FloatArray =
        PulseWaveformMath.synthesizeBroadbandImpulse(
            sampleRate = nativeSampleRate,
            polarityPositive = false,
            impulseDurationMs = 18f
        )

    private val deviceCallback = object : AudioDeviceCallback() {
        override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>?) {
            refreshOutputRoute()
        }

        override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>?) {
            refreshOutputRoute()
        }
    }

    init {
        audioManager.registerAudioDeviceCallback(deviceCallback, Handler(Looper.getMainLooper()))
        refreshOutputRoute()
        refreshMediaMuteStatus()
    }

    fun setPolarityMode(mode: PolaritySelection) {
        currentPolarityMode = mode
        val initialActive = when (mode) {
            PolaritySelection.POSITIVE -> DetectedPolarity.POSITIVE
            PolaritySelection.NEGATIVE -> DetectedPolarity.NEGATIVE
            PolaritySelection.BOTH -> _state.value.activePolarity.takeIf { it != DetectedPolarity.UNKNOWN }
                ?: DetectedPolarity.POSITIVE
        }
        _state.update { it.copy(polarityMode = mode, activePolarity = initialActive) }
    }

    fun setVolume(volume: Float) {
        val clamped = volume.coerceIn(0f, 1f)
        currentVolume = clamped
        _state.update { it.copy(volume = clamped) }
    }

    fun setOutputPreference(preference: OutputRoutePreference) {
        currentOutputPreference = preference
        _state.update { it.copy(outputPreference = preference) }
        applyPreferredDevice(activeTrack)
        refreshOutputRoute()
    }

    fun boostDeviceMediaVolume() {
        val maxVol = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
        val targetVol = (maxVol * 0.75f).roundToInt().coerceIn(1, maxVol)
        runCatching {
            audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, targetVol, AudioManager.FLAG_SHOW_UI)
        }
        refreshMediaMuteStatus()
    }

    fun playTestSound() {
        if (testSoundJob?.isActive == true) return
        refreshMediaMuteStatus()

        val vol = currentVolume
        if (vol <= 0.01f) {
            _state.update {
                it.copy(
                    errorMessage = "Volume/Gain bernilai 0%. Naikkan slider Volume Output untuk mendengar TEST SOUND.",
                    testSoundStatus = "GAGAL: Gain 0%"
                )
            }
            return
        }

        stop()

        testSoundJob = scope.launch {
            val sampleRate = nativeSampleRate
            val testFloat = PulseWaveformMath.synthesizeShortTestSound(sampleRate = sampleRate, durationMs = 500)
            val scaledFloat = FloatArray(testFloat.size) { (testFloat[it] * vol).coerceIn(-1f, 1f) }
            val peak = PulseWaveformMath.computePeakAmplitude(scaledFloat)

            if (peak <= 0.001f) {
                _state.update {
                    it.copy(
                        isTestingSound = false,
                        isAudioActive = false,
                        errorMessage = "Buffer TEST SOUND berisi sampel nol (peak=$peak).",
                        testSoundStatus = "ERROR: Buffer nol"
                    )
                }
                return@launch
            }

            val pcmShort = ShortArray(scaledFloat.size) { i ->
                (scaledFloat[i] * Short.MAX_VALUE).roundToInt()
                    .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
            }

            val attributes = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                .build()

            requestAudioFocus(attributes)

            val track = try {
                AudioTrack.Builder()
                    .setAudioAttributes(attributes)
                    .setAudioFormat(
                        AudioFormat.Builder()
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setSampleRate(sampleRate)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                            .build()
                    )
                    .setBufferSizeInBytes(pcmShort.size * 2)
                    .setTransferMode(AudioTrack.MODE_STATIC)
                    .build()
            } catch (e: Exception) {
                abandonAudioFocus()
                _state.update {
                    it.copy(
                        isTestingSound = false,
                        isAudioActive = false,
                        errorMessage = "TEST SOUND gagal membuat AudioTrack: ${e.localizedMessage ?: "Error"}",
                        testSoundStatus = "ERROR"
                    )
                }
                return@launch
            }

            if (track.state != AudioTrack.STATE_INITIALIZED) {
                track.release()
                abandonAudioFocus()
                _state.update {
                    it.copy(
                        isTestingSound = false,
                        isAudioActive = false,
                        errorMessage = "TEST SOUND: AudioTrack gagal diinisialisasi.",
                        testSoundStatus = "ERROR INIT"
                    )
                }
                return@launch
            }

            try {
                applyPreferredDevice(track)
                val written = track.write(pcmShort, 0, pcmShort.size)
                if (written <= 0) {
                    _state.update {
                        it.copy(
                            isTestingSound = false,
                            isAudioActive = false,
                            errorMessage = "TEST SOUND gagal menulis buffer PCM (kode $written).",
                            testSoundStatus = "ERROR WRITE"
                        )
                    }
                    return@launch
                }

                track.setVolume(1.0f)
                track.play()

                val isPlaying = track.playState == AudioTrack.PLAYSTATE_PLAYING
                _state.update {
                    it.copy(
                        isTestingSound = true,
                        isAudioActive = isPlaying,
                        audioEngineStatus = if (isPlaying) "RUNNING • TEST SOUND" else "STANDBY",
                        testSoundStatus = "MENGIRIM TEST SOUND (500 ms)...",
                        lastBufferPeak = peak,
                        errorMessage = if (!isPlaying) "AudioTrack gagal masuk mode PLAYING." else null
                    )
                }

                var elapsedMs = 0L
                while (isActive && elapsedMs < 850L) {
                    val head = runCatching { track.playbackHeadPosition.toLong() }.getOrDefault(0L)
                    _state.update { it.copy(playbackHeadFrames = head) }
                    if (head >= pcmShort.size && elapsedMs >= 520L) break
                    delay(40L)
                    elapsedMs += 40L
                }

                val finalHead = runCatching { track.playbackHeadPosition.toLong() }.getOrDefault(0L)
                _state.update {
                    it.copy(
                        isTestingSound = false,
                        isAudioActive = false,
                        audioEngineStatus = "SIAP • BROADBAND ${formatKhz(sampleRate)}",
                        playbackHeadFrames = finalHead,
                        testSoundStatus = if (isPlaying && finalHead > 0L) {
                            "TEST SOUND OK • Peak ${(peak * 100).roundToInt()}% • $finalHead frames"
                        } else if (isPlaying) {
                            "TEST SOUND selesai (head=0 — cek audio device)"
                        } else {
                            "GAGAL"
                        }
                    )
                }
            } catch (e: Exception) {
                _state.update {
                    it.copy(
                        isTestingSound = false,
                        isAudioActive = false,
                        errorMessage = "TEST SOUND error: ${e.localizedMessage ?: "Error"}",
                        testSoundStatus = "ERROR"
                    )
                }
            } finally {
                abandonAudioFocus()
                runCatching {
                    if (track.playState == AudioTrack.PLAYSTATE_PLAYING) {
                        track.stop()
                    }
                }
                track.release()
            }
        }
    }

    fun start() {
        if (playJob?.isActive == true) return
        testSoundJob?.cancel()
        testSoundJob = null
        refreshMediaMuteStatus()

        if (currentVolume <= 0.01f) {
            _state.update {
                it.copy(
                    isRunning = false,
                    isAudioActive = false,
                    errorMessage = "Gain / Volume bernilai 0%. Naikkan Volume Output terlebih dahulu."
                )
            }
            return
        }

        val templatePeak = PulseWaveformMath.computePeakAmplitude(positiveImpulseTemplate)
        if (templatePeak <= 0.001f) {
            _state.update {
                it.copy(
                    isRunning = false,
                    isAudioActive = false,
                    errorMessage = "Buffer impuls broadband gagal dibuat (semua sampel bernilai nol)."
                )
            }
            return
        }

        _state.update {
            it.copy(
                errorMessage = null,
                impulseCount = 0,
                playbackHeadFrames = 0L,
                audioEngineStatus = "MENGINISIALISASI BROADBAND..."
            )
        }

        playJob = scope.launch {
            val sampleRate = nativeSampleRate
            val minBufferBytes = AudioTrack.getMinBufferSize(
                sampleRate,
                AudioFormat.CHANNEL_OUT_MONO,
                AudioFormat.ENCODING_PCM_16BIT
            )
            if (minBufferBytes <= 0) {
                _state.update {
                    it.copy(
                        isRunning = false,
                        isAudioActive = false,
                        audioEngineStatus = "ERROR HARDWARE",
                        errorMessage = "Perangkat audio tidak mendukung output PCM ${formatKhz(sampleRate)}."
                    )
                }
                return@launch
            }

            val chunkSamples = maxOf(1024, minBufferBytes / 2)
            val bufferBytes = maxOf(minBufferBytes * 2, chunkSamples * 2 * 2)

            val attributes = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                .build()

            requestAudioFocus(attributes)

            val track = try {
                AudioTrack.Builder()
                    .setAudioAttributes(attributes)
                    .setAudioFormat(
                        AudioFormat.Builder()
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setSampleRate(sampleRate)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                            .build()
                    )
                    .setBufferSizeInBytes(bufferBytes)
                    .setTransferMode(AudioTrack.MODE_STREAM)
                    .build()
            } catch (e: Exception) {
                abandonAudioFocus()
                _state.update {
                    it.copy(
                        isRunning = false,
                        isAudioActive = false,
                        audioEngineStatus = "ERROR INIT",
                        errorMessage = "Gagal menginisialisasi AudioTrack: ${e.localizedMessage ?: "Error perangkat"}"
                    )
                }
                return@launch
            }

            if (track.state != AudioTrack.STATE_INITIALIZED) {
                track.release()
                abandonAudioFocus()
                _state.update {
                    it.copy(
                        isRunning = false,
                        isAudioActive = false,
                        audioEngineStatus = "ERROR INIT",
                        errorMessage = "AudioTrack gagal diinisialisasi oleh sistem Android."
                    )
                }
                return@launch
            }

            activeTrack = track
            applyPreferredDevice(track)
            track.setVolume(1.0f)

            try {
                // 120ms warmup silence so AudioFlinger & emulator sinks are fully open before Impulse #1
                val warmupSilence = ShortArray((sampleRate * 0.12f).roundToInt())
                track.write(warmupSilence, 0, warmupSilence.size, AudioTrack.WRITE_BLOCKING)
                track.play()

                if (track.playState != AudioTrack.PLAYSTATE_PLAYING) {
                    _state.update {
                        it.copy(
                            isRunning = false,
                            isAudioActive = false,
                            audioEngineStatus = "ERROR PLAYSTATE",
                            errorMessage = "AudioTrack gagal masuk ke status PLAYING."
                        )
                    }
                    return@launch
                }

                val pcmBuffer = ShortArray(chunkSamples)
                val intervalSamples = sampleRate // 1.00 second automatic interval
                val scopeDecayThresholdSamples = (sampleRate * 0.28f).roundToInt()

                var sampleInBeat = 0
                var beatIndex = 0
                var alternatingPositive = true
                var currentBeatPositive = true
                var scopeClearedForBeat = false

                while (isActive) {
                    val mode = currentPolarityMode
                    val vol = currentVolume

                    for (i in 0 until chunkSamples) {
                        if (sampleInBeat == 0) {
                            currentBeatPositive = when (mode) {
                                PolaritySelection.POSITIVE -> {
                                    alternatingPositive = true
                                    true
                                }
                                PolaritySelection.NEGATIVE -> {
                                    alternatingPositive = false
                                    false
                                }
                                PolaritySelection.BOTH -> {
                                    val usePos = alternatingPositive
                                    alternatingPositive = !alternatingPositive
                                    usePos
                                }
                            }
                            beatIndex += 1
                            scopeClearedForBeat = false

                            val template = if (currentBeatPositive) {
                                positiveImpulseTemplate
                            } else {
                                negativeImpulseTemplate
                            }
                            val bufferPeak = (PulseWaveformMath.computePeakAmplitude(template) * vol).coerceIn(0f, 1f)
                            val activePol = if (currentBeatPositive) {
                                DetectedPolarity.POSITIVE
                            } else {
                                DetectedPolarity.NEGATIVE
                            }

                            val headFrames = runCatching { track.playbackHeadPosition.toLong() }.getOrDefault(0L)
                            ImpulseReferenceRegistry.recordImpulse(
                                sequenceNumber = beatIndex,
                                polarity = activePol,
                                sampleRateHz = sampleRate
                            )
                            val timestampLabel = SimpleDateFormat("HH:mm:ss.SSS", Locale.US).format(Date())

                            _state.update {
                                it.copy(
                                    isRunning = true,
                                    isAudioActive = track.playState == AudioTrack.PLAYSTATE_PLAYING,
                                    audioEngineStatus = "BROADBAND • ${formatKhz(sampleRate)}",
                                    activePolarity = activePol,
                                    isImpulseFiring = true,
                                    impulseCount = beatIndex,
                                    lastImpulseTimestampLabel = timestampLabel,
                                    lastBufferPeak = bufferPeak,
                                    playbackHeadFrames = headFrames
                                )
                            }
                        }

                        val activeTemplate = if (currentBeatPositive) {
                            positiveImpulseTemplate
                        } else {
                            negativeImpulseTemplate
                        }

                        val sampleFloat = if (sampleInBeat < activeTemplate.size) {
                            (activeTemplate[sampleInBeat] * vol).coerceIn(-1f, 1f)
                        } else {
                            0f
                        }

                        pcmBuffer[i] = (sampleFloat * Short.MAX_VALUE).roundToInt()
                            .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()

                        sampleInBeat += 1
                        if (sampleInBeat >= intervalSamples) {
                            sampleInBeat = 0
                        }
                    }

                    if (!scopeClearedForBeat && sampleInBeat >= scopeDecayThresholdSamples) {
                        scopeClearedForBeat = true
                        val headFrames = runCatching { track.playbackHeadPosition.toLong() }.getOrDefault(0L)
                        _state.update {
                            it.copy(
                                isImpulseFiring = false,
                                playbackHeadFrames = headFrames
                            )
                        }
                    }

                    val written = track.write(pcmBuffer, 0, pcmBuffer.size, AudioTrack.WRITE_BLOCKING)
                    if (written < 0) {
                        _state.update {
                            it.copy(
                                isRunning = false,
                                isAudioActive = false,
                                isImpulseFiring = false,
                                audioEngineStatus = "ERROR WRITE ($written)",
                                errorMessage = "Kegagalan penulisan buffer audio (kode $written)."
                            )
                        }
                        break
                    }
                }
            } catch (e: Exception) {
                _state.update {
                    it.copy(
                        isRunning = false,
                        isAudioActive = false,
                        isImpulseFiring = false,
                        audioEngineStatus = "ERROR RUNTIME",
                        errorMessage = "Gangguan pemutaran audio: ${e.localizedMessage ?: "Error"}"
                    )
                }
            } finally {
                activeTrack = null
                abandonAudioFocus()
                runCatching {
                    if (track.playState == AudioTrack.PLAYSTATE_PLAYING) {
                        track.pause()
                        track.flush()
                    }
                    track.stop()
                }
                track.release()
                _state.update {
                    it.copy(
                        isRunning = false,
                        isAudioActive = false,
                        isImpulseFiring = false,
                        audioEngineStatus = "SIAP • BROADBAND ${formatKhz(sampleRate)}"
                    )
                }
            }
        }
    }

    fun stop() {
        playJob?.cancel()
        playJob = null
        ImpulseReferenceRegistry.clear()
        _state.update {
            it.copy(
                isRunning = false,
                isAudioActive = false,
                isImpulseFiring = false,
                lastImpulseTimestampLabel = "--",
                audioEngineStatus = "SIAP • BROADBAND ${formatKhz(nativeSampleRate)}"
            )
        }
    }

    fun release() {
        stop()
        ImpulseReferenceRegistry.clear()
        testSoundJob?.cancel()
        testSoundJob = null
        runCatching { audioManager.unregisterAudioDeviceCallback(deviceCallback) }
        scope.cancel()
    }

    fun refreshMediaMuteStatus() {
        val currentVol = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
        val maxVol = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
        _state.update {
            it.copy(
                deviceMediaVolume = currentVol,
                deviceMediaMaxVolume = maxVol,
                isDeviceMediaMuted = currentVol == 0
            )
        }
    }

    private fun requestAudioFocus(attributes: AudioAttributes) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
                .setAudioAttributes(attributes)
                .setWillPauseWhenDucked(false)
                .build()
            audioFocusRequest = req
            audioManager.requestAudioFocus(req)
        } else {
            @Suppress("DEPRECATION")
            audioManager.requestAudioFocus(
                null,
                AudioManager.STREAM_MUSIC,
                AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK
            )
        }
    }

    private fun abandonAudioFocus() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            audioFocusRequest?.let { audioManager.abandonAudioFocusRequest(it) }
            audioFocusRequest = null
        } else {
            @Suppress("DEPRECATION")
            audioManager.abandonAudioFocus(null)
        }
    }

    private fun applyPreferredDevice(track: AudioTrack?) {
        if (track == null) return
        if (currentOutputPreference == OutputRoutePreference.SPEAKER) {
            val speakerDevice = audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
                .firstOrNull { it.type == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER }
            track.preferredDevice = speakerDevice
        } else {
            track.preferredDevice = null
        }
    }

    private fun refreshOutputRoute() {
        val outputs = audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
        val detectedRoute = when {
            currentOutputPreference == OutputRoutePreference.SPEAKER -> AudioOutputRoute.SPEAKER
            outputs.any {
                it.type == AudioDeviceInfo.TYPE_WIRED_HEADPHONES ||
                    it.type == AudioDeviceInfo.TYPE_WIRED_HEADSET ||
                    it.type == AudioDeviceInfo.TYPE_USB_HEADSET ||
                    it.type == AudioDeviceInfo.TYPE_USB_DEVICE
            } -> AudioOutputRoute.HEADPHONE
            outputs.any {
                it.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP ||
                    it.type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO ||
                    it.type == AudioDeviceInfo.TYPE_BLE_HEADSET ||
                    it.type == AudioDeviceInfo.TYPE_BLE_SPEAKER
            } -> AudioOutputRoute.BLUETOOTH
            outputs.any { it.type == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER } -> AudioOutputRoute.SPEAKER
            else -> AudioOutputRoute.AUTO
        }
        _state.update { it.copy(outputRoute = detectedRoute) }
    }

    private fun formatKhz(rateHz: Int): String {
        val khz = rateHz / 1000f
        return if (rateHz % 1000 == 0) "${rateHz / 1000} kHz" else String.format(java.util.Locale.US, "%.1f kHz", khz)
    }
}
