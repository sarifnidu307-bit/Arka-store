package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BluetoothAudio
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Speaker
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.VolumeOff
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.R
import com.example.audio.AudioOutputRoute
import com.example.audio.DetectedPolarity
import com.example.audio.OutputRoutePreference
import com.example.audio.PolaritySelection
import com.example.audio.TransmitterState
import com.example.ui.components.CircularPulseIndicator
import com.example.ui.components.InstrumentTopBar
import com.example.ui.components.SegmentedLevelMeter
import com.example.ui.components.SegmentedPolaritySelector
import com.example.ui.theme.BorderHairline
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.InstrumentPanel
import com.example.ui.theme.InstrumentPanelElevated
import com.example.ui.theme.ObsidianBlack
import com.example.ui.theme.PolarityNegativeRed
import com.example.ui.theme.PolarityYellow
import com.example.ui.theme.SignalGreen
import com.example.ui.theme.StandbyGray
import com.example.ui.theme.UnknownAmber
import kotlin.math.roundToInt

@Composable
fun TransmitterScreen(
    state: TransmitterState,
    onBack: () -> Unit,
    onSelectPolarity: (PolaritySelection) -> Unit,
    onVolumeChange: (Float) -> Unit,
    onToggleOutputPreference: (OutputRoutePreference) -> Unit,
    onRefreshMediaVolume: () -> Unit,
    onBoostMediaVolume: () -> Unit,
    onTestSound: () -> Unit,
    onStart: () -> Unit,
    onStop: () -> Unit,
    modifier: Modifier = Modifier
) {
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                onRefreshMediaVolume()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // Steady PULSE OUT LED: Blue for Transmitter; Polarity badge: Blue (+), Red (-), Yellow (Both), Gray (Standby)
    val isPulseOutLit = (state.isRunning && state.isImpulseFiring) || state.isTestingSound

    val pulseOutColor = ElectricBlue

    val polarityColor = when {
        !state.isRunning && !state.isTestingSound -> StandbyGray
        state.isTestingSound -> ElectricBlue
        state.polarityMode == PolaritySelection.BOTH -> PolarityYellow
        state.activePolarity == DetectedPolarity.NEGATIVE -> PolarityNegativeRed
        else -> ElectricBlue
    }

    val polarityBadgeText = when {
        !state.isRunning && !state.isTestingSound -> "STANDBY"
        state.isTestingSound -> "TEST SOUND"
        state.polarityMode == PolaritySelection.POSITIVE -> "POSITIVE (+)"
        state.polarityMode == PolaritySelection.NEGATIVE -> "NEGATIVE (-)"
        state.activePolarity == DetectedPolarity.POSITIVE -> "BOTH • AKTIF (+)"
        else -> "BOTH • AKTIF (-)"
    }

    val topStatusLabel = when {
        state.errorMessage != null -> "AUDIO ERROR"
        state.isAudioActive -> "AUDIO ACTIVE"
        else -> "STANDBY"
    }

    val topStatusColor = when {
        state.errorMessage != null -> PolarityNegativeRed
        state.isAudioActive -> SignalGreen
        else -> StandbyGray
    }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 620.dp)
        ) {
            InstrumentTopBar(
                title = stringResource(R.string.mode_transmitter),
                subtitle = "BROADBAND AUDIO IMPULSE • 1.0s INTERVAL",
                statusLabel = topStatusLabel,
                statusColor = topStatusColor,
                isLive = state.isAudioActive,
                onBackClick = onBack
            )

            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                if (state.errorMessage != null) {
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("tx_error_banner"),
                        shape = RoundedCornerShape(12.dp),
                        color = PolarityNegativeRed.copy(alpha = 0.14f),
                        border = BorderStroke(1.dp, PolarityNegativeRed.copy(alpha = 0.6f))
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.WarningAmber,
                                contentDescription = null,
                                tint = PolarityNegativeRed
                            )
                            Text(
                                text = state.errorMessage,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }

                if (state.isDeviceMediaMuted || state.deviceMediaVolume <= 2) {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        color = UnknownAmber.copy(alpha = 0.14f),
                        border = BorderStroke(1.dp, UnknownAmber.copy(alpha = 0.55f))
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.VolumeOff,
                                contentDescription = null,
                                tint = UnknownAmber
                            )
                            Text(
                                text = "Volume media Android rendah (${state.deviceMediaVolume}/${state.deviceMediaMaxVolume}). Naikkan agar suara speaker terdengar jelas.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedButton(
                                onClick = onBoostMediaVolume,
                                modifier = Modifier.height(48.dp),
                                border = BorderStroke(1.dp, UnknownAmber)
                            ) {
                                Text("Naikkan", style = MaterialTheme.typography.labelMedium, color = UnknownAmber)
                            }
                        }
                    }
                }

                // Steady Blue PULSE OUT Indicator — box stays still on every beat
                CircularPulseIndicator(
                    label = "PULSE OUT",
                    sublabel = when {
                        state.isTestingSound -> "Menguji sinyal suara singkat ke speaker..."
                        state.isRunning -> "Broadband impulse aktif • ${state.sampleRateHz} Hz • Interval 1.0 detik"
                        else -> "Broadband impulse siap (${state.sampleRateHz} Hz) • Tekan START"
                    },
                    isLit = isPulseOutLit,
                    isArmed = state.isRunning,
                    activeColor = pulseOutColor,
                    polarityBadgeText = polarityBadgeText,
                    polarityBadgeColor = polarityColor,
                    modifier = Modifier.testTag("tx_pulse_out_indicator")
                )

                // AUDIO ACTIVE & TEST SOUND Bar
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    color = if (state.isAudioActive) SignalGreen.copy(alpha = 0.10f) else InstrumentPanel,
                    border = BorderStroke(
                        width = if (state.isAudioActive) 1.5.dp else 1.dp,
                        color = if (state.isAudioActive) SignalGreen else BorderHairline
                    )
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(12.dp)
                                    .clip(CircleShape)
                                    .background(if (state.isAudioActive) SignalGreen else StandbyGray.copy(alpha = 0.5f))
                            )
                            Column {
                                Text(
                                    text = if (state.isAudioActive) "AUDIO ACTIVE" else "AUDIO STANDBY",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (state.isAudioActive) SignalGreen else StandbyGray,
                                    modifier = Modifier.testTag("tx_audio_active_indicator")
                                )
                                Text(
                                    text = if (state.impulseCount > 0) {
                                        "Ref #${state.impulseCount} • ${state.lastImpulseTimestampLabel} • ${state.playbackHeadFrames}f"
                                    } else {
                                        "${state.audioEngineStatus} • ${state.playbackHeadFrames}f"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.testTag("tx_impulse_reference_label")
                                )
                            }
                        }

                        OutlinedButton(
                            onClick = onTestSound,
                            enabled = !state.isTestingSound,
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("tx_test_sound_button"),
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.outlinedButtonColors(
                                containerColor = ElectricBlue.copy(alpha = 0.14f),
                                contentColor = ElectricBlue
                            ),
                            border = BorderStroke(1.dp, ElectricBlue.copy(alpha = 0.7f))
                        ) {
                            Icon(
                                imageVector = Icons.Filled.VolumeUp,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (state.isTestingSound) "TESTING..." else "TEST SOUND",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }

                if (state.testSoundStatus != null) {
                    Text(
                        text = "Status Test Sound: ${state.testSoundStatus}",
                        style = MaterialTheme.typography.labelSmall,
                        color = ElectricBlue,
                        modifier = Modifier.padding(horizontal = 4.dp)
                    )
                }

                // Polarity Mode Selection (+ Blue / - Red / Both Yellow)
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    color = InstrumentPanel,
                    border = BorderStroke(1.dp, BorderHairline)
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = stringResource(R.string.label_polarity_mode).uppercase(),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = when (state.polarityMode) {
                                    PolaritySelection.POSITIVE -> "Tekanan Awal Positif (+)"
                                    PolaritySelection.NEGATIVE -> "Terbalik 180° Negatif (-)"
                                    PolaritySelection.BOTH -> "Bergantian + dan - tiap 1 dtk"
                                },
                                style = MaterialTheme.typography.labelMedium,
                                color = when (state.polarityMode) {
                                    PolaritySelection.POSITIVE -> ElectricBlue
                                    PolaritySelection.NEGATIVE -> PolarityNegativeRed
                                    PolaritySelection.BOTH -> PolarityYellow
                                }
                            )
                        }

                        SegmentedPolaritySelector(
                            selected = state.polarityMode,
                            onSelect = onSelectPolarity,
                            testTagPrefix = "tx_polarity"
                        )
                    }
                }

                // Output Volume & Hardware Route (Auto / Speaker)
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    color = InstrumentPanel,
                    border = BorderStroke(1.dp, BorderHairline)
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        val volPercent = (state.volume * 100f).roundToInt()
                        SegmentedLevelMeter(
                            label = stringResource(R.string.label_volume).uppercase(),
                            valueText = "$volPercent%",
                            fraction = state.volume,
                            isWarningZone = true
                        )

                        Slider(
                            value = state.volume,
                            onValueChange = onVolumeChange,
                            valueRange = 0f..1f,
                            colors = SliderDefaults.colors(
                                thumbColor = if (state.volume > 0.85f) UnknownAmber else ElectricBlue,
                                activeTrackColor = if (state.volume > 0.85f) UnknownAmber else ElectricBlue,
                                inactiveTrackColor = BorderHairline
                            ),
                            modifier = Modifier.testTag("tx_volume_slider")
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                val routeIcon = when (state.outputRoute) {
                                    AudioOutputRoute.HEADPHONE -> Icons.Filled.Headphones
                                    AudioOutputRoute.BLUETOOTH -> Icons.Filled.BluetoothAudio
                                    AudioOutputRoute.SPEAKER -> Icons.Filled.Speaker
                                    AudioOutputRoute.AUTO -> Icons.Filled.GraphicEq
                                }
                                Icon(
                                    imageVector = routeIcon,
                                    contentDescription = null,
                                    tint = ElectricBlue,
                                    modifier = Modifier.size(18.dp)
                                )
                                Column {
                                    Text(
                                        text = stringResource(R.string.label_output_route).uppercase(),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = state.outputRoute.label,
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }

                            val nextPref = if (state.outputPreference == OutputRoutePreference.AUTO) {
                                OutputRoutePreference.SPEAKER
                            } else {
                                OutputRoutePreference.AUTO
                            }
                            OutlinedButton(
                                onClick = { onToggleOutputPreference(nextPref) },
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("tx_route_toggle"),
                                shape = RoundedCornerShape(10.dp),
                                colors = ButtonDefaults.outlinedButtonColors(
                                    containerColor = InstrumentPanelElevated,
                                    contentColor = ElectricBlue
                                ),
                                border = BorderStroke(1.dp, BorderHairline)
                            ) {
                                Text(
                                    text = if (state.outputPreference == OutputRoutePreference.SPEAKER) {
                                        "Mode: Paksa Speaker"
                                    } else {
                                        "Mode: Auto/Default"
                                    },
                                    style = MaterialTheme.typography.labelMedium
                                )
                            }
                        }
                    }
                }

                // Primary START / STOP Transport Controls
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Button(
                        onClick = onStart,
                        enabled = !state.isRunning,
                        modifier = Modifier
                            .weight(1f)
                            .height(58.dp)
                            .testTag("tx_start_button"),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = ElectricBlue,
                            contentColor = ObsidianBlack,
                            disabledContainerColor = ElectricBlue.copy(alpha = 0.22f),
                            disabledContentColor = ElectricBlue.copy(alpha = 0.6f)
                        )
                    ) {
                        Icon(
                            imageVector = Icons.Filled.PlayArrow,
                            contentDescription = null,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.btn_start),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    Button(
                        onClick = onStop,
                        enabled = state.isRunning,
                        modifier = Modifier
                            .weight(1f)
                            .height(58.dp)
                            .testTag("tx_stop_button"),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = PolarityNegativeRed,
                            contentColor = MaterialTheme.colorScheme.onError,
                            disabledContainerColor = InstrumentPanelElevated,
                            disabledContentColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                        )
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Stop,
                            contentDescription = null,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.btn_stop),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
}
