package me.rerere.rikkahub.ui.theme.presets

import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import me.rerere.rikkahub.ui.theme.PresetTheme

/** Material mapping of the messenger palette so every settings page matches the chat screens. */
val ZeroThemePreset by lazy {
    PresetTheme(id = "zero", name = { Text("ZeroChat") }, standardLight = light, standardDark = dark)
}

private val dark = darkColorScheme(
    primary = Color(0xFF21C063), onPrimary = Color(0xFF0B1014),
    primaryContainer = Color(0xFF103629), onPrimaryContainer = Color(0xFFD9FDD3),
    secondary = Color(0xFF21C063), onSecondary = Color(0xFF0B1014),
    secondaryContainer = Color(0xFF103629), onSecondaryContainer = Color(0xFFD9FDD3),
    tertiary = Color(0xFFA791FE), onTertiary = Color(0xFF0B1014),
    tertiaryContainer = Color(0xFF2C2550), onTertiaryContainer = Color(0xFFDAD2FF),
    error = Color(0xFFF15C6D), onError = Color(0xFF0B1014),
    errorContainer = Color(0xFF3B1D22), onErrorContainer = Color(0xFFFFD9DD),
    background = Color(0xFF0B1014), onBackground = Color(0xFFF7F8FA),
    surface = Color(0xFF0B1014), onSurface = Color(0xFFF7F8FA),
    surfaceVariant = Color(0xFF1F272A), onSurfaceVariant = Color(0xFF8D9598),
    outline = Color(0xFF3B4348), outlineVariant = Color(0xFF23282C),
    inverseSurface = Color(0xFFF7F8FA), inverseOnSurface = Color(0xFF0B1014), inversePrimary = Color(0xFF1B8755),
    surfaceDim = Color(0xFF0B1014), surfaceBright = Color(0xFF28343A),
    surfaceContainerLowest = Color(0xFF0B1014), surfaceContainerLow = Color(0xFF13181C),
    surfaceContainer = Color(0xFF13181C), surfaceContainerHigh = Color(0xFF1F272A),
    surfaceContainerHighest = Color(0xFF23282C),
)

private val light = lightColorScheme(
    primary = Color(0xFF1B8755), onPrimary = Color.White,
    primaryContainer = Color(0xFFD9FDD3), onPrimaryContainer = Color(0xFF0B3B25),
    secondary = Color(0xFF1B8755), onSecondary = Color.White,
    secondaryContainer = Color(0xFFD9FDD3), onSecondaryContainer = Color(0xFF0B3B25),
    tertiary = Color(0xFF6F55D9), onTertiary = Color.White,
    tertiaryContainer = Color(0xFFE7E0FF), onTertiaryContainer = Color(0xFF2C1C6B),
    error = Color(0xFFB80531), onError = Color.White,
    errorContainer = Color(0xFFFDE8EB), onErrorContainer = Color(0xFF7A0A22),
    background = Color.White, onBackground = Color(0xFF0A0A0A),
    surface = Color.White, onSurface = Color(0xFF0A0A0A),
    surfaceVariant = Color(0xFFF6F5F4), onSurfaceVariant = Color(0xFF636261),
    outline = Color(0xFFBDBBB9), outlineVariant = Color(0xFFE6E4E2),
    surfaceDim = Color(0xFFEDEBE9), surfaceBright = Color.White,
    surfaceContainerLowest = Color.White, surfaceContainerLow = Color(0xFFFAF9F8),
    surfaceContainer = Color(0xFFF6F5F4), surfaceContainerHigh = Color(0xFFF0EEEC),
    surfaceContainerHighest = Color(0xFFEAE8E6),
)
