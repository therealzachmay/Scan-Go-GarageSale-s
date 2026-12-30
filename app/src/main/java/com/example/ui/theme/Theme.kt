package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val LightColorScheme = lightColorScheme(
    primary = AsphaltInk,
    onPrimary = PurePaper,
    primaryContainer = SignalAmberContainer,
    onPrimaryContainer = OnSignalAmberContainer,
    secondary = TransitEmerald,
    onSecondary = PurePaper,
    secondaryContainer = TransitEmeraldContainer,
    onSecondaryContainer = OnTransitEmeraldContainer,
    tertiary = SignalAmber,
    onTertiary = PurePaper,
    tertiaryContainer = SignalAmberContainer,
    onTertiaryContainer = OnSignalAmberContainer,
    error = StopCrimson,
    onError = PurePaper,
    errorContainer = StopCrimsonContainer,
    onErrorContainer = OnStopCrimsonContainer,
    background = WarmCardstock,
    onBackground = AsphaltInk,
    surface = PurePaper,
    onSurface = AsphaltInk,
    surfaceVariant = SoftPaper,
    onSurfaceVariant = SlateMuted,
    surfaceContainerLowest = PurePaper,
    surfaceContainerLow = Color(0xFFFDFBF7),
    surfaceContainer = SoftPaper,
    surfaceContainerHigh = PaperVariant,
    surfaceContainerHighest = Color(0xFFE3DDD0),
    outline = PaperOutline,
    outlineVariant = PaperOutlineSubtle
)

private val DarkColorScheme = darkColorScheme(
    primary = SignalAmberBright,
    onPrimary = AsphaltInk,
    primaryContainer = DarkAmberContainer,
    onPrimaryContainer = SignalAmberContainer,
    secondary = Color(0xFF34D399),
    onSecondary = Color(0xFF022C22),
    secondaryContainer = DarkEmeraldContainer,
    onSecondaryContainer = TransitEmeraldContainer,
    tertiary = SignalAmberBright,
    onTertiary = AsphaltInk,
    tertiaryContainer = DarkAmberContainer,
    onTertiaryContainer = SignalAmberContainer,
    error = Color(0xFFF87171),
    onError = Color(0xFF450A0A),
    errorContainer = DarkCrimsonContainer,
    onErrorContainer = StopCrimsonContainer,
    background = NightAsphalt,
    onBackground = NightTextPrimary,
    surface = ElevatedSlate,
    onSurface = NightTextPrimary,
    surfaceVariant = SlateContainer,
    onSurfaceVariant = NightTextSecondary,
    surfaceContainerLowest = Color(0xFF0D1116),
    surfaceContainerLow = Color(0xFF161B22),
    surfaceContainer = ElevatedSlate,
    surfaceContainerHigh = SlateContainer,
    surfaceContainerHighest = Color(0xFF2B3544),
    outline = SlateOutline,
    outlineVariant = Color(0xFF28303E)
)

val AppShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun ScanGoTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme

    MaterialTheme(
        colorScheme = colorScheme,
        typography = AppTypography,
        shapes = AppShapes,
        content = content
    )
}
