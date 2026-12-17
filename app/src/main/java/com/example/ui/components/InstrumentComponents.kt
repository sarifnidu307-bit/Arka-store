package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.audio.PolaritySelection
import com.example.ui.theme.BorderHairline
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.GridLineSubtle
import com.example.ui.theme.InstrumentPanel
import com.example.ui.theme.ObsidianBlack
import com.example.ui.theme.PolarityNegativeRed
import com.example.ui.theme.PolarityYellow
import com.example.ui.theme.SignalGreen
import com.example.ui.theme.StandbyGray
import com.example.ui.theme.UnknownAmber

@Composable
fun InstrumentTopBar(
    title: String,
    subtitle: String,
    statusLabel: String,
    statusColor: Color,
    isLive: Boolean,
    onBackClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(
            onClick = onBackClick,
            modifier = Modifier.testTag("back_button")
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = stringResource(R.string.cd_back),
                tint = MaterialTheme.colorScheme.onSurface
            )
        }

        Spacer(modifier = Modifier.width(6.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        Surface(
            shape = RoundedCornerShape(50),
            color = statusColor.copy(alpha = 0.14f),
            border = BorderStroke(1.dp, statusColor.copy(alpha = 0.55f))
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(if (isLive) statusColor else statusColor.copy(alpha = 0.45f))
                )
                Text(
                    text = statusLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = statusColor,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

/**
 * Hardware-style circular LED pulse indicator driven strictly by real audio state
 * (PULSE OUT for Transmitter, PULSE IN for Receiver).
 */
@Composable
fun CircularPulseIndicator(
    label: String,
    sublabel: String,
    isLit: Boolean,
    isArmed: Boolean,
    activeColor: Color,
    polarityBadgeText: String,
    polarityBadgeColor: Color,
    size: Dp = 128.dp,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = InstrumentPanel,
        border = BorderStroke(
            width = 1.5.dp,
            color = if (isArmed || isLit) activeColor.copy(alpha = 0.65f) else BorderHairline
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            InstrumentPanel,
                            ObsidianBlack.copy(alpha = 0.90f)
                        )
                    )
                )
                .padding(vertical = 22.dp, horizontal = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Box(
                modifier = Modifier.size(size),
                contentAlignment = Alignment.Center
            ) {
                Canvas(modifier = Modifier.size(size)) {
                    val radius = this.size.minDimension / 2f
                    val center = Offset(this.size.width / 2f, this.size.height / 2f)

                    // Outer dark instrument bezel ring
                    drawCircle(
                        color = ObsidianBlack,
                        radius = radius,
                        center = center
                    )
                    drawCircle(
                        color = if (isLit) activeColor else if (isArmed) activeColor.copy(alpha = 0.45f) else StandbyGray.copy(alpha = 0.35f),
                        radius = radius - 3.dp.toPx(),
                        center = center,
                        style = Stroke(width = 2.5.dp.toPx())
                    )

                    // Outer glow ring when active
                    if (isLit) {
                        drawCircle(
                            brush = Brush.radialGradient(
                                colors = listOf(
                                    activeColor.copy(alpha = 0.45f),
                                    activeColor.copy(alpha = 0.10f),
                                    Color.Transparent
                                ),
                                center = center,
                                radius = radius
                            ),
                            radius = radius,
                            center = center
                        )
                    }

                    // Inner core LED circle
                    val ledRadius = radius * 0.56f
                    drawCircle(
                        color = when {
                            isLit -> activeColor
                            isArmed -> activeColor.copy(alpha = 0.18f)
                            else -> StandbyGray.copy(alpha = 0.16f)
                        },
                        radius = ledRadius,
                        center = center
                    )
                    drawCircle(
                        color = if (isLit) Color.White.copy(alpha = 0.65f) else BorderHairline,
                        radius = ledRadius,
                        center = center,
                        style = Stroke(width = 1.5.dp.toPx())
                    )
                }

                Text(
                    text = if (isArmed || isLit) "ON" else "OFF",
                    style = MaterialTheme.typography.labelLarge,
                    color = when {
                        isLit -> ObsidianBlack
                        isArmed -> activeColor
                        else -> StandbyGray
                    },
                    fontWeight = FontWeight.Bold
                )
            }

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.headlineMedium,
                    color = if (isArmed || isLit) activeColor else MaterialTheme.colorScheme.onSurface,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = sublabel,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    minLines = 2
                )
            }

            // Polarity Color Pill (Blue=POSITIVE, Red=NEGATIVE, Yellow=BOTH, Gray=STANDBY)
            Surface(
                shape = RoundedCornerShape(50),
                color = polarityBadgeColor.copy(alpha = 0.15f),
                border = BorderStroke(1.2.dp, polarityBadgeColor.copy(alpha = 0.75f))
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(10.dp)
                            .clip(CircleShape)
                            .background(polarityBadgeColor)
                    )
                    Text(
                        text = polarityBadgeText,
                        style = MaterialTheme.typography.labelLarge,
                        color = polarityBadgeColor,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

/**
 * Polarity selection controls with strict color coding:
 * - POSITIVE (+) -> Electric Blue
 * - NEGATIVE (-) -> Red
 * - BOTH (+ / -) -> Yellow
 */
@Composable
fun SegmentedPolaritySelector(
    selected: PolaritySelection,
    onSelect: (PolaritySelection) -> Unit,
    testTagPrefix: String,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        PolaritySelection.entries.forEach { option ->
            val isSelected = option == selected
            val optionColor = when (option) {
                PolaritySelection.POSITIVE -> ElectricBlue
                PolaritySelection.NEGATIVE -> PolarityNegativeRed
                PolaritySelection.BOTH -> PolarityYellow
            }

            OutlinedButton(
                onClick = { onSelect(option) },
                modifier = Modifier
                    .weight(1f)
                    .height(54.dp)
                    .testTag("${testTagPrefix}_${option.name.lowercase()}"),
                shape = RoundedCornerShape(12.dp),
                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 4.dp),
                colors = ButtonDefaults.outlinedButtonColors(
                    containerColor = if (isSelected) optionColor.copy(alpha = 0.18f) else InstrumentPanel,
                    contentColor = if (isSelected) optionColor else MaterialTheme.colorScheme.onSurfaceVariant
                ),
                border = BorderStroke(
                    width = if (isSelected) 1.6.dp else 1.dp,
                    color = if (isSelected) optionColor else BorderHairline
                )
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = option.symbol,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = when (option) {
                            PolaritySelection.POSITIVE -> "Positive"
                            PolaritySelection.NEGATIVE -> "Negative"
                            PolaritySelection.BOTH -> "Both"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@Composable
fun SegmentedLevelMeter(
    label: String,
    valueText: String,
    fraction: Float,
    isWarningZone: Boolean = false,
    segmentCount: Int = 22,
    modifier: Modifier = Modifier
) {
    val clamped = fraction.coerceIn(0f, 1f)
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = valueText,
                style = MaterialTheme.typography.labelLarge,
                color = if (isWarningZone && clamped > 0.85f) PolarityNegativeRed else ElectricBlue
            )
        }

        Spacer(modifier = Modifier.height(6.dp))

        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(14.dp)
        ) {
            val gap = 3.dp.toPx()
            val segWidth = (size.width - gap * (segmentCount - 1)) / segmentCount
            val activeCount = (clamped * segmentCount).toInt()

            for (i in 0 until segmentCount) {
                val x = i * (segWidth + gap)
                val ratio = i.toFloat() / segmentCount.toFloat()
                val segColor = when {
                    ratio < 0.55f -> SignalGreen
                    ratio < 0.82f -> ElectricBlue
                    ratio < 0.92f -> UnknownAmber
                    else -> PolarityNegativeRed
                }
                val isLit = i < activeCount
                drawRoundRect(
                    color = if (isLit) segColor else GridLineSubtle.copy(alpha = 0.7f),
                    topLeft = Offset(x, 0f),
                    size = Size(segWidth, size.height),
                    cornerRadius = CornerRadius(2.dp.toPx(), 2.dp.toPx())
                )
            }
        }
    }
}
