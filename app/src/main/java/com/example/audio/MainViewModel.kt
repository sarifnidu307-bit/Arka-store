package com.example.audio

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import kotlinx.coroutines.flow.StateFlow

class MainViewModel(application: Application) : AndroidViewModel(application) {
    private val transmitterEngine = TransmitterEngine(application)
    private val receiverEngine = ReceiverEngine(application)

    val transmitterState: StateFlow<TransmitterState> = transmitterEngine.state
    val receiverState: StateFlow<ReceiverState> = receiverEngine.state

    // Transmitter controls (True Audio Impulse Generator - fixed 1.0s transient pulse)
    fun setTransmitterPolarity(mode: PolaritySelection) = transmitterEngine.setPolarityMode(mode)
    fun setTransmitterVolume(volume: Float) = transmitterEngine.setVolume(volume)
    fun setTransmitterOutputPreference(pref: OutputRoutePreference) =
        transmitterEngine.setOutputPreference(pref)
    fun refreshDeviceMediaVolume() = transmitterEngine.refreshMediaMuteStatus()
    fun boostDeviceMediaVolume() = transmitterEngine.boostDeviceMediaVolume()

    fun playTestSound() = transmitterEngine.playTestSound()
    fun startTransmitter() = transmitterEngine.start()
    fun stopTransmitter() = transmitterEngine.stop()

    // Receiver controls
    fun refreshMicPermission(): Boolean = receiverEngine.refreshPermission()
    fun setReceiverTargetFilter(filter: PolaritySelection) = receiverEngine.setTargetFilter(filter)
    fun calibrateReceiver() = receiverEngine.calibrate()
    fun startReceiver() = receiverEngine.start()
    fun stopReceiver() = receiverEngine.stop()

    override fun onCleared() {
        transmitterEngine.release()
        receiverEngine.release()
        super.onCleared()
    }
}
