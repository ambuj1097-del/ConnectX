package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val DarkColorScheme = darkColorScheme(
    primary = Emerald500,
    onPrimary = Navy950,
    primaryContainer = Emerald900,
    onPrimaryContainer = Emerald300,
    secondary = Emerald400,
    onSecondary = Navy950,
    secondaryContainer = Navy800,
    onSecondaryContainer = TextLight,
    tertiary = ReadBlue,
    background = Navy950,
    onBackground = TextLight,
    surface = Navy900,
    onSurface = TextLight,
    surfaceVariant = Navy850,
    onSurfaceVariant = TextMutedDark,
    surfaceContainerLowest = Navy950,
    surfaceContainerLow = Navy900,
    surfaceContainer = Navy850,
    surfaceContainerHigh = Navy800,
    surfaceContainerHighest = Navy700,
    outline = Navy700,
    outlineVariant = Navy800,
    error = DangerRed,
    onError = Color.White
)

private val LightColorScheme = lightColorScheme(
    primary = Emerald600,
    onPrimary = Color.White,
    primaryContainer = MintSurface,
    onPrimaryContainer = Emerald900,
    secondary = Navy800,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFDBEAFE),
    onSecondaryContainer = Navy900,
    tertiary = Emerald500,
    background = MintBg,
    onBackground = NavyText,
    surface = PureWhite,
    onSurface = NavyText,
    surfaceVariant = MintSurface,
    onSurfaceVariant = SlateText,
    surfaceContainerLowest = PureWhite,
    surfaceContainerLow = Color(0xFFF7FBF9),
    surfaceContainer = MintSurface,
    surfaceContainerHigh = Color(0xFFD7EBE0),
    surfaceContainerHighest = MintBorder,
    outline = MintBorder,
    outlineVariant = Color(0xFFE2ECE6),
    error = DangerRedDark,
    onError = Color.White
)

@Composable
fun ConnectXTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
    MaterialTheme(
        colorScheme = colorScheme,
        typography = ConnectXTypography,
        content = content
    )
}
