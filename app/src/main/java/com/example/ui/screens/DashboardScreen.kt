package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Speaker
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.theme.BorderHairline
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.InstrumentPanel
import com.example.ui.theme.InstrumentPanelElevated
import com.example.ui.theme.ObsidianBlack
import com.example.ui.theme.PolarityNegativeRed
import com.example.ui.theme.PolarityYellow
import com.example.ui.theme.SignalGreen
import com.example.ui.theme.StandbyGray

@Composable
fun DashboardScreen(
    isTransmitterRunning: Boolean,
    isReceiverListening: Boolean,
    onOpenTransmitter: () -> Unit,
    onOpenReceiver: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        ObsidianBlack,
                        Color(0xFF08101A),
                        ObsidianBlack
                    )
                )
            ),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 620.dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 20.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            InstrumentHeaderBanner(
                isTxRunning = isTransmitterRunning,
                isRxListening = isReceiverListening
            )

            // Dual Primary Hardware Indicators Preview
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                CompactIndicatorPill(
                    label = "PULSE OUT",
                    sublabel = if (isTransmitterRunning) "TRANSMITTING" else "STANDBY",
                    accentColor = ElectricBlue,
                    isActive = isTransmitterRunning,
                    modifier = Modifier.weight(1f)
                )
                CompactIndicatorPill(
                    label = "PULSE IN",
                    sublabel = if (isReceiverListening) "RECEIVING" else "STANDBY",
                    accentColor = SignalGreen,
                    isActive = isReceiverListening,
                    modifier = Modifier.weight(1f)
                )
            }

            Text(
                text = "PILIH MODE PENGUKURAN",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            // Large Button 1: TRANSMITTER
            ModeLauncherCard(
                title = stringResource(R.string.mode_transmitter),
                subtitle = stringResource(R.string.mode_transmitter_desc),
                badgeText = if (isTransmitterRunning) "PULSE OUT" else "GENERATOR",
                accentColor = ElectricBlue,
                icon = Icons.Filled.GraphicEq,
                iconContentDescription = stringResource(R.string.cd_transmitter_icon),
                isLive = isTransmitterRunning,
                onClick = onOpenTransmitter,
                modifier = Modifier.testTag("dashboard_transmitter_button")
            )

            // Large Button 2: RECEIVER
            ModeLauncherCard(
                title = stringResource(R.string.mode_receiver),
                subtitle = stringResource(R.string.mode_receiver_desc),
                badgeText = if (isReceiverListening) "PULSE IN" else "ANALYZER",
                accentColor = SignalGreen,
                icon = Icons.Filled.Mic,
                iconContentDescription = stringResource(R.string.cd_receiver_icon),
                isLive = isReceiverListening,
                onClick = onOpenReceiver,
                modifier = Modifier.testTag("dashboard_receiver_button")
            )

            // Polarity Color Standard Legend & Calibration Guide
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                color = InstrumentPanel,
                border = BorderStroke(1.dp, BorderHairline)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Tune,
                            contentDescription = null,
                            tint = ElectricBlue,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "KODE WARNA & PROSEDUR UJI",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        LegendDot(label = "POSITIVE (+)", color = ElectricBlue)
                        LegendDot(label = "NEGATIVE (-)", color = PolarityNegativeRed)
                        LegendDot(label = "BOTH", color = PolarityYellow)
                        LegendDot(label = "STANDBY", color = StandbyGray)
                    }

                    Text(
                        text = "1. Aktifkan Transmitter (PULSE OUT) menuju speaker atau sistem PA.\n" +
                            "2. Buka Receiver (PULSE IN) dan arahkan mikrofon 5–30 cm di depan speaker.\n" +
                            "3. Amati hasil deteksi: POSITIVE (+), NEGATIVE (-), atau UNKNOWN.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun CompactIndicatorPill(
    label: String,
    sublabel: String,
    accentColor: Color,
    isActive: Boolean,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = InstrumentPanel,
        border = BorderStroke(1.dp, if (isActive) accentColor else BorderHairline)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(18.dp)
                    .clip(CircleShape)
                    .background(if (isActive) accentColor else accentColor.copy(alpha = 0.18f))
                    .border(1.5.dp, accentColor.copy(alpha = if (isActive) 1f else 0.5f), CircleShape)
            )
            Column {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelLarge,
                    color = if (isActive) accentColor else MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = sublabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (isActive) accentColor else StandbyGray
                )
            }
        }
    }
}

@Composable
private fun LegendDot(label: String, color: Color) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(color)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun InstrumentHeaderBanner(
    isTxRunning: Boolean,
    isRxListening: Boolean
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = InstrumentPanel,
        border = BorderStroke(1.dp, BorderHairline)
    ) {
        Column(
            modifier = Modifier
                .background(
                    Brush.horizontalGradient(
                        colors = listOf(
                            ElectricBlue.copy(alpha = 0.12f),
                            InstrumentPanel,
                            SignalGreen.copy(alpha = 0.10f)
                        )
                    )
                )
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(ObsidianBlack)
                        .border(1.dp, ElectricBlue.copy(alpha = 0.55f), RoundedCornerShape(10.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Filled.Speaker,
                        contentDescription = null,
                        tint = ElectricBlue,
                        modifier = Modifier.size(22.dp)
                    )
                }
                Column {
                    Text(
                        text = stringResource(R.string.app_header_title),
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = stringResource(R.string.app_header_subtitle),
                        style = MaterialTheme.typography.labelSmall,
                        color = ElectricBlue
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SpecTag(text = "44.1 kHz PCM", color = MaterialTheme.colorScheme.onSurfaceVariant)
                SpecTag(text = "SINGLE IMPULSE", color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (isTxRunning || isRxListening) {
                    SpecTag(
                        text = when {
                            isTxRunning && isRxListening -> "TX+RX LIVE"
                            isTxRunning -> "TX LIVE"
                            else -> "RX LIVE"
                        },
                        color = SignalGreen
                    )
                }
            }
        }
    }
}

@Composable
private fun SpecTag(text: String, color: Color) {
    Surface(
        shape = RoundedCornerShape(6.dp),
        color = ObsidianBlack.copy(alpha = 0.75f),
        border = BorderStroke(1.dp, BorderHairline)
    ) {
        Text(
            text = text,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            style = MaterialTheme.typography.labelSmall,
            color = color
        )
    }
}

@Composable
private fun ModeLauncherCard(
    title: String,
    subtitle: String,
    badgeText: String,
    accentColor: Color,
    icon: ImageVector,
    iconContentDescription: String,
    isLive: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = InstrumentPanelElevated,
        border = BorderStroke(
            width = if (isLive) 2.dp else 1.2.dp,
            color = if (isLive) accentColor else accentColor.copy(alpha = 0.45f)
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.horizontalGradient(
                        colors = listOf(
                            accentColor.copy(alpha = 0.14f),
                            Color.Transparent
                        )
                    )
                )
                .padding(20.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(58.dp)
                    .clip(CircleShape)
                    .background(accentColor.copy(alpha = 0.16f))
                    .border(1.5.dp, accentColor.copy(alpha = 0.6f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = iconContentDescription,
                    tint = accentColor,
                    modifier = Modifier.size(30.dp)
                )
            }

            Spacer(modifier = Modifier.width(16.dp))

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = accentColor.copy(alpha = if (isLive) 0.28f else 0.14f)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            if (isLive) {
                                Box(
                                    modifier = Modifier
                                        .size(6.dp)
                                        .clip(CircleShape)
                                        .background(accentColor)
                                )
                            }
                            Text(
                                text = badgeText,
                                style = MaterialTheme.typography.labelSmall,
                                color = accentColor,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }

                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Spacer(modifier = Modifier.width(10.dp))

            Icon(
                imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                contentDescription = null,
                tint = accentColor,
                modifier = Modifier.size(24.dp)
            )
        }
    }
}
