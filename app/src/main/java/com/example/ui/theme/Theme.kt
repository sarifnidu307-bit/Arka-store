package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val PhaseCheckerDarkScheme = darkColorScheme(
    primary = ElectricBlue,
    onPrimary = ObsidianBlack,
    primaryContainer = ElectricBlueContainer,
    onPrimaryContainer = ElectricBlueBright,
    secondary = SignalGreen,
    onSecondary = ObsidianBlack,
    secondaryContainer = SignalGreenContainer,
    onSecondaryContainer = SignalGreen,
    tertiary = UnknownAmber,
    onTertiary = ObsidianBlack,
    tertiaryContainer = UnknownAmberContainer,
    onTertiaryContainer = UnknownAmber,
    error = PolarityNegativeRed,
    onError = TextPrimary,
    errorContainer = PolarityNegativeContainer,
    onErrorContainer = PolarityNegativeRed,
    background = ObsidianBlack,
    onBackground = TextPrimary,
    surface = InstrumentSurface,
    onSurface = TextPrimary,
    surfaceVariant = InstrumentPanel,
    onSurfaceVariant = TextSecondary,
    surfaceContainerHigh = InstrumentPanelElevated,
    outline = BorderHairline,
    outlineVariant = GridLineSubtle
)

private val InstrumentShapes = Shapes(
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(16.dp),
    extraLarge = RoundedCornerShape(20.dp)
)

@Composable
fun PhaseCheckerTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = PhaseCheckerDarkScheme,
        typography = AppTypography,
        shapes = InstrumentShapes,
        content = content
    )
}
