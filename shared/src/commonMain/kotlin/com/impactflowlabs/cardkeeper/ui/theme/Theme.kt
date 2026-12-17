package com.impactflowlabs.cardkeeper.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val DarkColorScheme = darkColorScheme(
    primary = DarkPrimary,
    onPrimary = DarkOnPrimary,
    secondary = DarkAccent,
    onSecondary = DarkOnAccent,
    tertiary = DarkWarning,
    onTertiary = DarkSurfaceBase,
    tertiaryContainer = DarkWarningSurface,
    onTertiaryContainer = DarkWarning,
    background = DarkSurfaceBase,
    onBackground = DarkInkPrimary,
    surface = DarkSurfaceRaised,
    onSurface = DarkInkPrimary,
    surfaceVariant = DarkSurfaceSunken,
    onSurfaceVariant = DarkInkSecondary,
    error = DarkDanger,
    onError = DarkSurfaceBase,
    outline = DarkBorderHairline
)

val LightColorScheme = lightColorScheme(
    primary = LightPrimary,
    onPrimary = LightOnPrimary,
    secondary = LightAccent,
    onSecondary = LightOnAccent,
    tertiary = LightWarning,
    onTertiary = LightInkPrimary,
    tertiaryContainer = LightWarningSurface,
    onTertiaryContainer = LightInkPrimary,
    background = LightSurfaceBase,
    onBackground = LightInkPrimary,
    surface = LightSurfaceRaised,
    onSurface = LightInkPrimary,
    surfaceVariant = LightSurfaceSunken,
    onSurfaceVariant = LightInkSecondary,
    error = LightDanger,
    onError = Color.White,
    outline = LightBorderHairline
)

@Composable
fun CardKeeperTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        content = content
    )
}
