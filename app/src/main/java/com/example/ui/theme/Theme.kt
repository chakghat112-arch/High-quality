package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val OpenWaveDarkScheme = darkColorScheme(
    primary = WarmAmber,
    onPrimary = OnAmberDark,
    primaryContainer = AmberContainerDark,
    onPrimaryContainer = WarmAmber,
    secondary = CopperAccent,
    onSecondary = OnAmberDark,
    secondaryContainer = CopperContainerDark,
    onSecondaryContainer = WarmAmber,
    tertiary = OfflineMint,
    onTertiary = OnAmberDark,
    tertiaryContainer = OfflineMintContainer,
    onTertiaryContainer = OfflineMint,
    background = StudioObsidian,
    onBackground = OffWhiteText,
    surface = StudioSurface,
    onSurface = OffWhiteText,
    surfaceVariant = StudioSurfaceElevated,
    onSurfaceVariant = MutedSlateText,
    surfaceContainerLow = StudioSurface,
    surfaceContainer = StudioSurfaceElevated,
    surfaceContainerHigh = StudioSurfaceHighest,
    outline = StudioOutline,
    outlineVariant = StudioOutline,
    error = ErrorCoral,
    errorContainer = ErrorContainerDark,
    onErrorContainer = ErrorCoral
)

private val OpenWaveLightScheme = lightColorScheme(
    primary = CopperPrimaryLight,
    onPrimary = LightSurface,
    primaryContainer = AmberContainerLight,
    onPrimaryContainer = CharcoalInk,
    secondary = DeepAmber,
    onSecondary = CharcoalInk,
    secondaryContainer = LightSurfaceVariant,
    onSecondaryContainer = CharcoalInk,
    tertiary = OfflineEmeraldLight,
    onTertiary = LightSurface,
    tertiaryContainer = OfflineEmeraldContainerLight,
    onTertiaryContainer = OfflineEmeraldLight,
    background = WarmPaper,
    onBackground = CharcoalInk,
    surface = LightSurface,
    onSurface = CharcoalInk,
    surfaceVariant = LightSurfaceVariant,
    onSurfaceVariant = MutedInk,
    surfaceContainerLow = LightSurface,
    surfaceContainer = LightSurfaceVariant,
    surfaceContainerHigh = LightSurfaceVariant,
    outline = LightOutline,
    outlineVariant = LightOutline,
    error = ErrorCoral,
    errorContainer = ErrorContainerDark,
    onErrorContainer = LightSurface
)

val OpenWaveShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun OpenWaveTheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) OpenWaveDarkScheme else OpenWaveLightScheme
    MaterialTheme(
        colorScheme = colorScheme,
        typography = OpenWaveTypography,
        shapes = OpenWaveShapes,
        content = content
    )
}
