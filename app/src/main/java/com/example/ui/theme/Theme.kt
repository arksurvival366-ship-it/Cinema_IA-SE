package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val VoxLivreDarkColorScheme = darkColorScheme(
    primary = BurnishedGold,
    onPrimary = ObsidianBg,
    primaryContainer = BurnishedGoldDark,
    onPrimaryContainer = BurnishedGoldSoft,
    secondary = FemaleRose,
    onSecondary = ObsidianBg,
    secondaryContainer = FemaleRoseContainer,
    onSecondaryContainer = FemaleRose,
    tertiary = MaleCyan,
    onTertiary = ObsidianBg,
    tertiaryContainer = MaleCyanContainer,
    onTertiaryContainer = MaleCyan,
    background = ObsidianBg,
    onBackground = WarmIvory,
    surface = StudioSurface,
    onSurface = WarmIvory,
    surfaceVariant = StudioSurfaceVariant,
    onSurfaceVariant = MutedSlate,
    surfaceContainerLow = StudioSurface,
    surfaceContainer = StudioSurfaceVariant,
    surfaceContainerHigh = StudioCardElevated,
    outline = StudioBorder,
    outlineVariant = StudioBorder,
    error = ErrorCoral,
    onError = ObsidianBg,
    errorContainer = ErrorCoralContainer,
    onErrorContainer = ErrorCoral
)

val VoxLivreShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun VoxLivreTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = VoxLivreDarkColorScheme,
        typography = VoxLivreTypography,
        shapes = VoxLivreShapes,
        content = content
    )
}
