package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable

private val NavBridgeDarkColorScheme = darkColorScheme(
    primary = RoyalBlue,
    onPrimary = CrispOffWhite,
    primaryContainer = RoyalBlueContainer,
    onPrimaryContainer = CrispOffWhite,
    secondary = RoyalBlueGlow,
    onSecondary = ObsidianBackground,
    secondaryContainer = SubtleSurface,
    onSecondaryContainer = CrispOffWhite,
    tertiary = MutedSlate,
    onTertiary = ObsidianBackground,
    background = ObsidianBackground,
    onBackground = CrispOffWhite,
    surface = ElevatedSurface,
    onSurface = CrispOffWhite,
    surfaceVariant = RecessedSurface,
    onSurfaceVariant = MutedSlate,
    outline = HairlineBorder,
    outlineVariant = SubtleSurface
)

@Composable
fun NavBridgeTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = NavBridgeDarkColorScheme,
        typography = NavBridgeTypography,
        content = content
    )
}
