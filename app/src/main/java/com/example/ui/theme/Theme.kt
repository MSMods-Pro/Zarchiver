package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import com.example.data.ThemeMode

data class PackRightExtendedColors(
    val elevatedSurface: Color,
    val mutedText: Color,
    val mint: Color,
    val amber: Color,
    val danger: Color,
    val borderSubtle: Color
)

val LocalPackRightColors = staticCompositionLocalOf {
    PackRightExtendedColors(
        elevatedSurface = ElevatedDark,
        mutedText = MutedTextDark,
        mint = MintAccent,
        amber = AmberAccent,
        danger = DangerRed,
        borderSubtle = OutlineDark
    )
}

private val DarkColorScheme = darkColorScheme(
    primary = MintAccent,
    onPrimary = MintDarkContrast,
    primaryContainer = Color(0xFF153D34),
    onPrimaryContainer = MintAccent,
    secondary = AmberAccent,
    onSecondary = AmberDarkContrast,
    secondaryContainer = Color(0xFF3A290D),
    onSecondaryContainer = AmberAccent,
    tertiary = Color(0xFF38BDF8),
    onTertiary = Color(0xFF072536),
    background = BackgroundDark,
    onBackground = TextDark,
    surface = SurfaceDark,
    onSurface = TextDark,
    surfaceVariant = ElevatedDark,
    onSurfaceVariant = MutedTextDark,
    outline = OutlineDark,
    outlineVariant = Color(0xFF25303D),
    error = DangerRed,
    onError = Color.White,
    errorContainer = Color(0xFF47181B),
    onErrorContainer = Color(0xFFFFB4B6)
)

private val LightColorScheme = lightColorScheme(
    primary = MintLightPrimary,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFD0F5EA),
    onPrimaryContainer = Color(0xFF04382A),
    secondary = Color(0xFFB46900),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFFFE7C2),
    onSecondaryContainer = Color(0xFF3D2200),
    tertiary = Color(0xFF0369A1),
    onTertiary = Color.White,
    background = BackgroundLight,
    onBackground = TextLight,
    surface = SurfaceLight,
    onSurface = TextLight,
    surfaceVariant = ElevatedLight,
    onSurfaceVariant = MutedTextLight,
    outline = OutlineLight,
    outlineVariant = Color(0xFFE0E8F0),
    error = DangerLight,
    onError = Color.White,
    errorContainer = Color(0xFFFEE2E2),
    onErrorContainer = Color(0xFF7F1D1D)
)

@Composable
fun PackRightTheme(
    themeMode: ThemeMode = ThemeMode.DARK,
    content: @Composable () -> Unit
) {
    val isDark = when (themeMode) {
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
    }
    val colorScheme = if (isDark) DarkColorScheme else LightColorScheme
    val extendedColors = if (isDark) {
        PackRightExtendedColors(
            elevatedSurface = ElevatedDark,
            mutedText = MutedTextDark,
            mint = MintAccent,
            amber = AmberAccent,
            danger = DangerRed,
            borderSubtle = OutlineDark
        )
    } else {
        PackRightExtendedColors(
            elevatedSurface = ElevatedLight,
            mutedText = MutedTextLight,
            mint = MintLightPrimary,
            amber = Color(0xFFB46900),
            danger = DangerLight,
            borderSubtle = OutlineLight
        )
    }

    CompositionLocalProvider(LocalPackRightColors provides extendedColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = PackRightTypography,
            shapes = PackRightShapes,
            content = content
        )
    }
}
