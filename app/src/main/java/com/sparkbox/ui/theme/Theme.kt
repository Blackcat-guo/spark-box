package com.sparkbox.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

/** iOS 风格色值，与签到盒保持一致的观感。 */
object IosColors {
    val Accent = Color(0xFF007AFF)
    val Success = Color(0xFF34C759)
    val Warning = Color(0xFFFF9500)
    val Danger = Color(0xFFFF3B30)
    val LightBackground = Color(0xFFF2F2F7)
    val LightCard = Color(0xFFFFFFFF)
    val DarkBackground = Color(0xFF000000)
    val DarkCard = Color(0xFF1C1C1E)
    val Divider = Color(0xFFC6C6C8)
}

private val LightColors = lightColorScheme(
    primary = IosColors.Accent,
    onPrimary = Color.White,
    primaryContainer = IosColors.Accent,
    secondary = IosColors.Warning,
    error = IosColors.Danger,
    background = IosColors.LightBackground,
    surface = IosColors.LightCard,
    onSurface = Color(0xFF1C1C1E)
)

private val DarkColors = darkColorScheme(
    primary = IosColors.Accent,
    onPrimary = Color.White,
    primaryContainer = IosColors.Accent,
    secondary = IosColors.Warning,
    error = IosColors.Danger,
    background = IosColors.DarkBackground,
    surface = IosColors.DarkCard,
    onSurface = Color(0xFFFFFFFF)
)

@Composable
fun SparkBoxTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    MaterialTheme(colorScheme = if (darkTheme) DarkColors else LightColors, content = content)
}
