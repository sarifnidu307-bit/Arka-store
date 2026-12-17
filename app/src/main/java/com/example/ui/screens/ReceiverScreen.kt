package com.example.ui.screens

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.R
import com.example.audio.BandImpulseStatus
import com.example.audio.DetectedPolarity
import com.example.audio.PolaritySelection
import com.example.audio.ReceiverState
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
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun ReceiverScreen(
    state: ReceiverState,
    onBack: () -> Unit,
    onRefreshPermission: () -> Boolean,
    onSelectFilter: (PolaritySelection) -> Unit,
    onCalibrate: () -> Unit,
    onStartListening: () -> Unit,
    onStopListening: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var permissionDeniedOnce by remember { mutableStateOf(false) }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        onRefreshPermission()
        if (granted) {
            permissionDeniedOnce = false
            onStartListening()
        } else {
            permissionDeniedOnce = true
        }
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                onRefreshPermission()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    // Real-time PULSE IN state: lights up ONLY when mic captures real signal above analysis floor
    val isReceivingSignal = state.isListening &&
        (state.positivePeak >= 0.032f || state.negativePeak >= 0.032f || state.detectedPolarity != DetectedPolarity.UNKNOWN)

    // Color convention: Blue=POSITIVE, Red=NEGATIVE, Yellow=UNKNOWN/BOTH, Gray=STANDBY
    val polarityColor = when {
        !state.isListening -> StandbyGray
        state.detectedPolarity == DetectedPolarity.POSITIVE -> ElectricBlue
        state.detectedPolarity == DetectedPolarity.NEGATIVE -> PolarityNegativeRed
        else -> PolarityYellow
    }

    val polarityText = when (state.detectedPolarity) {
        DetectedPolarity.POSITIVE -> stringResource(R.string.result_positive)
        DetectedPolarity.NEGATIVE -> stringResource(R.string.result_negative)
        DetectedPolarity.UNKNOWN -> stringResource(R.string.result_unknown)
    }

    val pulseBadgeText = when {
        !state.isListening -> "STANDBY"
        state.detectedPolarity == DetectedPolarity.POSITIVE -> "POSITIVE (+)"
        state.detectedPolarity == DetectedPolarity.NEGATIVE -> "NEGATIVE (-)"
        else -> "UNKNOWN"
    }

    val qualityLabel = when {
        !state.isListening -> "OFF"
        state.confidencePercent >= 80 -> "TINGGI (${state.confidencePercent}%)"
        state.confidencePercent >= 50 -> "CUKUP (${state.confidencePercent}%)"
        else -> "RENDAH (${state.confidencePercent}%)"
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
                title = stringResource(R.string.mode_receiver),
                subtitle = "MICROPHONE IMPULSE ANALYZER",
                statusLabel = when {
                    !state.hasMicPermission -> "NO MIC"
                    isReceivingSignal -> "PULSE IN"
                    state.isListening -> "MIC LIVE"
                    else -> "STANDBY"
                },
                statusColor = when {
                    !state.hasMicPermission -> PolarityNegativeRed
                    state.isListening -> SignalGreen
                    else -> StandbyGray
                },
                isLive = isReceivingSignal,
                onBackClick = onBack
            )

            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                if (!state.hasMicPermission) {
                    MicPermissionCard(
                        deniedOnce = permissionDeniedOnce,
                        onRequestPermission = {
                            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                        },
                        onOpenSettings = {
                            val intent = Intent(
                                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                Uri.fromParts("package", context.packageName, null)
                            )
                            context.startActivity(intent)
                        }
                    )
                }

                if (state.errorMessage != null && state.hasMicPermission) {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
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
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedButton(
                                onClick = onStartListening,
                                modifier = Modifier.height(48.dp)
                            ) {
                                Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(stringResource(R.string.btn_retry), style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                }

                // Primary Green Circular PULSE IN Indicator (no waveform/frequency graphs)
                CircularPulseIndicator(
                    label = "PULSE IN",
                    sublabel = when {
                        isReceivingSignal -> "Sinyal audio diterima (${state.signalLevelDb.roundToInt()} dBFS)"
                        state.isListening -> "Mikrofon aktif • Menunggu impuls speaker..."
                        else -> "Tekan START untuk mulai analisis mikrofon"
                    },
                    isLit = isReceivingSignal,
                    isArmed = state.isListening,
                    activeColor = SignalGreen,
                    polarityBadgeText = pulseBadgeText,
                    polarityBadgeColor = polarityColor,
                    modifier = Modifier.testTag("rx_pulse_in_indicator")
                )

                // Dedicated Polarity Detection Verdict Panel (POSITIVE / NEGATIVE / UNKNOWN)
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("rx_polarity_result_card"),
                    shape = RoundedCornerShape(16.dp),
                    color = InstrumentPanel,
                    border = BorderStroke(
                        width = if (state.isListening && state.detectedPolarity != DetectedPolarity.UNKNOWN) 2.dp else 1.dp,
                        color = if (state.isListening) polarityColor.copy(alpha = 0.75f) else BorderHairline
                    )
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(
                                if (state.isListening) polarityColor.copy(alpha = 0.08f) else InstrumentPanel
                            )
                            .padding(vertical = 16.dp, horizontal = 16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "HASIL DETEKSI POLARITAS",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        Text(
                            text = if (state.isListening) polarityText else "STANDBY",
                            style = MaterialTheme.typography.displaySmall,
                            color = polarityColor,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.testTag("rx_polarity_verdict")
                        )

                        Text(
                            text = if (state.isListening) state.statusDetail else "Analyzer dalam kondisi STANDBY",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )

                        Spacer(modifier = Modifier.height(4.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceEvenly,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(
                                    text = "KEYAKINAN",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = if (state.isListening) "${state.confidencePercent}%" else "--",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = polarityColor,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.testTag("rx_confidence_value")
                                )
                            }

                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(
                                    text = "KORELASI",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = if (state.isListening) {
                                        String.format(Locale.US, "r=%+.2f", state.crossCorrelationScore)
                                    } else {
                                        "--"
                                    },
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.testTag("rx_correlation_value")
                                )
                            }

                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(
                                    text = "DELAY TX→RX",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = state.estimatedDelayMs?.let { "${it} ms" } ?: "--",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = SignalGreen,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.testTag("rx_delay_value")
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(2.dp))

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(16.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = String.format(Locale.US, "+PEAK %.2f", state.positivePeak),
                                style = MaterialTheme.typography.labelSmall,
                                color = ElectricBlue
                            )
                            Text(
                                text = String.format(Locale.US, "-PEAK %.2f", state.negativePeak),
                                style = MaterialTheme.typography.labelSmall,
                                color = PolarityNegativeRed
                            )
                        }
                    }
                }

                // Target Filter Selector (Positive Blue / Negative Red / Both Yellow)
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
                        Text(
                            text = stringResource(R.string.label_target_filter).uppercase(),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        SegmentedPolaritySelector(
                            selected = state.targetFilter,
                            onSelect = onSelectFilter,
                            testTagPrefix = "rx_filter"
                        )
                    }
                }

                // Calibration & Multi-Band Crossover Driver Analysis
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    color = InstrumentPanel,
                    border = BorderStroke(1.dp, BorderHairline)
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Tune,
                                    contentDescription = null,
                                    tint = ElectricBlue,
                                    modifier = Modifier.size(18.dp)
                                )
                                Column {
                                    Text(
                                        text = "KALIBRASI & CROSSOVER",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = if (state.isCalibrated) {
                                            "Noise lantai: ${state.calibratedNoiseDb.roundToInt()} dBFS"
                                        } else {
                                            "Belum dikalibrasi • Gunakan noise ruangan"
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (state.isCalibrated) SignalGreen else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }

                            OutlinedButton(
                                onClick = onCalibrate,
                                enabled = state.hasMicPermission && !state.isCalibrating,
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("rx_calibrate_button"),
                                shape = RoundedCornerShape(10.dp),
                                colors = ButtonDefaults.outlinedButtonColors(
                                    containerColor = ElectricBlue.copy(alpha = 0.12f),
                                    contentColor = ElectricBlue
                                ),
                                border = BorderStroke(1.dp, ElectricBlue.copy(alpha = 0.65f))
                            ) {
                                Text(
                                    text = if (state.isCalibrating) "KALIBRASI..." else "KALIBRASI",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            CrossoverBandChip(
                                band = state.crossoverResponse.lowBand,
                                isListening = state.isListening,
                                modifier = Modifier.weight(1f)
                            )
                            CrossoverBandChip(
                                band = state.crossoverResponse.midBand,
                                isListening = state.isListening,
                                modifier = Modifier.weight(1f)
                            )
                            CrossoverBandChip(
                                band = state.crossoverResponse.highBand,
                                isListening = state.isListening,
                                modifier = Modifier.weight(1f)
                            )
                        }

                        Text(
                            text = if (state.isListening) {
                                state.crossoverResponse.summaryNote
                            } else {
                                "Setiap speaker memiliki rentang driver berbeda; analisis per pita crossover membantu akurasi."
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                // Signal Level & Detection Quality Meters
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    color = InstrumentPanel,
                    border = BorderStroke(1.dp, BorderHairline)
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        SegmentedLevelMeter(
                            label = stringResource(R.string.label_signal_level).uppercase(),
                            valueText = if (state.isListening) "${state.signalLevelDb.roundToInt()} dBFS" else "-- dBFS",
                            fraction = if (state.isListening) state.signalLevelNormalized else 0f,
                            isWarningZone = true
                        )

                        SegmentedLevelMeter(
                            label = "TINGKAT KEYAKINAN DETEKSI",
                            valueText = qualityLabel,
                            fraction = if (state.isListening) state.confidencePercent / 100f else 0f,
                            isWarningZone = false
                        )
                    }
                }

                // Start / Stop Microphone Analyzer Button
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Button(
                        onClick = {
                            if (state.hasMicPermission) {
                                onStartListening()
                            } else {
                                micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                            }
                        },
                        enabled = !state.isListening,
                        modifier = Modifier
                            .weight(1f)
                            .height(58.dp)
                            .testTag("rx_start_button"),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = SignalGreen,
                            contentColor = ObsidianBlack,
                            disabledContainerColor = SignalGreen.copy(alpha = 0.22f),
                            disabledContentColor = SignalGreen.copy(alpha = 0.6f)
                        )
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Mic,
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
                        onClick = onStopListening,
                        enabled = state.isListening,
                        modifier = Modifier
                            .weight(1f)
                            .height(58.dp)
                            .testTag("rx_stop_button"),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = PolarityNegativeRed,
                            contentColor = MaterialTheme.colorScheme.onError,
                            disabledContainerColor = InstrumentPanelElevated,
                            disabledContentColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                        )
                    ) {
                        Icon(
                            imageVector = Icons.Filled.MicOff,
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

@Composable
private fun MicPermissionCard(
    deniedOnce: Boolean,
    onRequestPermission: () -> Unit,
    onOpenSettings: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("rx_permission_card"),
        shape = RoundedCornerShape(14.dp),
        color = ElectricBlue.copy(alpha = 0.10f),
        border = BorderStroke(1.dp, ElectricBlue.copy(alpha = 0.55f))
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.Mic,
                    contentDescription = null,
                    tint = ElectricBlue
                )
                Text(
                    text = stringResource(R.string.mic_permission_title),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }

            Text(
                text = if (deniedOnce) {
                    stringResource(R.string.mic_permission_denied)
                } else {
                    stringResource(R.string.mic_permission_desc)
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(
                    onClick = onRequestPermission,
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("rx_grant_mic_button"),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = ElectricBlue,
                        contentColor = ObsidianBlack
                    )
                ) {
                    Text(
                        text = stringResource(R.string.btn_grant_mic),
                        style = MaterialTheme.typography.labelLarge
                    )
                }

                if (deniedOnce) {
                    OutlinedButton(
                        onClick = onOpenSettings,
                        modifier = Modifier.height(48.dp),
                        border = BorderStroke(1.dp, BorderHairline)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Settings,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.btn_open_settings),
                            style = MaterialTheme.typography.labelMedium
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CrossoverBandChip(
    band: BandImpulseStatus,
    isListening: Boolean,
    modifier: Modifier = Modifier
) {
    val chipColor = when {
        !isListening || !band.isPresent -> StandbyGray
        band.polarity == DetectedPolarity.POSITIVE -> ElectricBlue
        band.polarity == DetectedPolarity.NEGATIVE -> PolarityNegativeRed
        else -> PolarityYellow
    }
    val statusText = when {
        !isListening || !band.isPresent -> "—"
        band.polarity == DetectedPolarity.POSITIVE -> "+ POS"
        band.polarity == DetectedPolarity.NEGATIVE -> "- NEG"
        else -> "UNK"
    }

    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(10.dp),
        color = ObsidianBlack,
        border = BorderStroke(1.dp, chipColor.copy(alpha = if (band.isPresent && isListening) 0.7f else 0.35f))
    ) {
        Column(
            modifier = Modifier.padding(vertical = 8.dp, horizontal = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = band.bandLabel,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = statusText,
                style = MaterialTheme.typography.labelLarge,
                color = chipColor,
                fontWeight = FontWeight.Bold
            )
        }
    }
}
