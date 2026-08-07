package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val DarkColorScheme = darkColorScheme(
    primary = ElegantPrimary,
    onPrimary = ElegantOnPrimary,
    secondary = ElegantSecondaryContainer,
    onSecondary = ElegantOnSecondaryContainer,
    secondaryContainer = ElegantSecondaryContainer,
    onSecondaryContainer = ElegantOnSecondaryContainer,
    tertiary = AccentGreen,
    onTertiary = ElegantOnPrimary,
    background = ElegantBackground,
    surface = ElegantSurface,
    onBackground = TextPrimary,
    onSurface = TextPrimary,
    surfaceVariant = ElegantSurfaceVariant,
    onSurfaceVariant = TextSecondary,
    outline = BorderColor,
    error = AccentRed,
    onError = Color.White
)

private val LightColorScheme = lightColorScheme(
    primary = ElegantPrimary,
    onPrimary = ElegantOnPrimary,
    secondary = ElegantSecondaryContainer,
    onSecondary = ElegantOnSecondaryContainer,
    secondaryContainer = ElegantSecondaryContainer,
    onSecondaryContainer = ElegantOnSecondaryContainer,
    tertiary = AccentGreen,
    background = SlateLight,
    surface = SlateCard,
    onBackground = SlateText,
    onSurface = SlateText,
    surfaceVariant = Color(0xFFE6E1E5),
    onSurfaceVariant = SlateTextSecondary,
    outline = Color(0xFFCCC2DC),
    error = AccentRed,
    onError = Color.White
)

@Composable
fun MyApplicationTheme(
    darkTheme: Boolean = true, // Default to Dark mode (matte black)
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        content = content
    )
}
