package com.pico.calcvault.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val BgPrimary = Color(0xFF0E1117)
val BgSurface = Color(0xFF171C26)
val BgSurfaceElevated = Color(0xFF202736)
val BgButtonDigit = Color(0xFF1D2330)
val BgButtonUtil = Color(0xFF2B3447)
val AccentPrimary = Color(0xFF5B76FF)
val AccentTeal = Color(0xFF2EC4B6)
val AccentAmber = Color(0xFFF5A524)
val AccentDanger = Color(0xFFEF5350)
val TextPrimary = Color(0xFFF1F5F9)
val TextSecondary = Color(0xFF94A3B8)
val BorderSubtle = Color(0xFF2A3244)

private val DarkColors = darkColorScheme(
    primary = AccentPrimary,
    onPrimary = Color.White,
    secondary = AccentTeal,
    onSecondary = Color(0xFF081414),
    background = BgPrimary,
    onBackground = TextPrimary,
    surface = BgSurface,
    onSurface = TextPrimary,
    surfaceVariant = BgSurfaceElevated,
    onSurfaceVariant = TextSecondary,
    error = AccentDanger,
    onError = Color.White,
    outline = BorderSubtle
)

@Composable
fun CalcVaultTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = DarkColors,
        content = content
    )
}
