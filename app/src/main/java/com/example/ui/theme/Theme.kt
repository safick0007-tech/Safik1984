package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val ObscuraDarkColorScheme = darkColorScheme(
    primary = TacticalCyan,
    onPrimary = TacticalCyanDark,
    primaryContainer = TacticalCyanContainer,
    onPrimaryContainer = TacticalCyan,
    secondary = TacticalEmerald,
    onSecondary = ObsidianCanvas,
    secondaryContainer = TacticalEmeraldContainer,
    onSecondaryContainer = TacticalEmerald,
    tertiary = TacticalAmber,
    onTertiary = ObsidianCanvas,
    tertiaryContainer = TacticalAmberContainer,
    onTertiaryContainer = TacticalAmber,
    error = TacticalCrimson,
    onError = ObsidianCanvas,
    errorContainer = TacticalCrimsonContainer,
    onErrorContainer = TacticalCrimson,
    background = ObsidianCanvas,
    onBackground = TextPrimaryDark,
    surface = ObsidianSurface,
    onSurface = TextPrimaryDark,
    surfaceVariant = ObsidianCard,
    onSurfaceVariant = TextSecondaryDark,
    surfaceContainerLowest = ObsidianCanvas,
    surfaceContainerLow = ObsidianSurface,
    surfaceContainer = ObsidianCard,
    surfaceContainerHigh = ObsidianCardHigh,
    surfaceContainerHighest = ObsidianBorderSubtle,
    outline = ObsidianBorder,
    outlineVariant = ObsidianBorderSubtle
)

private val ObscuraLightColorScheme = lightColorScheme(
    primary = TacticalCyanLight,
    onPrimary = TacticalLightSurface,
    primaryContainer = TacticalLightCard,
    onPrimaryContainer = TacticalCyanLight,
    secondary = TacticalEmeraldLight,
    onSecondary = TacticalLightSurface,
    tertiary = TacticalAmber,
    error = TacticalCrimson,
    background = TacticalLightCanvas,
    onBackground = TextPrimaryLight,
    surface = TacticalLightSurface,
    onSurface = TextPrimaryLight,
    surfaceVariant = TacticalLightCard,
    onSurfaceVariant = TextSecondaryLight,
    outline = TacticalLightBorder
)

val ObscuraShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(18.dp),
    extraLarge = RoundedCornerShape(24.dp)
)

@Composable
fun ObscuraTheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) ObscuraDarkColorScheme else ObscuraLightColorScheme
    MaterialTheme(
        colorScheme = colorScheme,
        typography = ObscuraTypography,
        shapes = ObscuraShapes,
        content = content
    )
}
