package com.sparkbox.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color

/**
 * v0.1 遗留的色值别名。
 *
 * 五个页面（首页 / 记录 / 设置 / 登录 / 诊断）和 MainActivity 仍在直接引用它，
 * 所以这里保留对象与字段名不变（取值与之前完全一致，不会改变已有页面观感）。
 * 新代码请改用 [IosTheme.colors]：它是随明暗主题切换的 iOS 语义色。
 */
object IosColors {
    val Accent: Color = IosLightPalette.systemBlue          // #007AFF
    val Success: Color = IosLightPalette.systemGreen        // #34C759
    val Warning: Color = IosLightPalette.systemOrange       // #FF9500
    val Danger: Color = IosLightPalette.systemRed           // #FF3B30
    val LightBackground: Color = IosLightPalette.groupedBackground
    val LightCard: Color = IosLightPalette.secondarySystemGroupedBackground
    val DarkBackground: Color = IosDarkPalette.groupedBackground
    val DarkCard: Color = IosDarkPalette.secondarySystemGroupedBackground
    val Divider: Color = IosLightPalette.separatorOpaque
}

/**
 * 把 iOS 色板映射成 Material 3 的 ColorScheme。
 *
 * 这样其它页面里残留的 Material 组件（Button / OutlinedTextField / TextButton /
 * HorizontalDivider）也会跟着变成 iOS 色，而不用逐页改。
 */
private fun iosLightColorScheme(p: IosPalette) = lightColorScheme(
    primary = p.systemBlue,
    onPrimary = Color.White,
    primaryContainer = p.systemBlue,
    onPrimaryContainer = Color.White,
    secondary = p.systemGreen,
    onSecondary = Color.White,
    secondaryContainer = p.systemFill,
    onSecondaryContainer = p.label,
    tertiary = p.systemOrange,
    onTertiary = Color.White,
    tertiaryContainer = p.tertiarySystemFill,
    onTertiaryContainer = p.label,
    background = p.groupedBackground,
    onBackground = p.label,
    surface = p.secondarySystemGroupedBackground,
    onSurface = p.label,
    surfaceVariant = p.tertiarySystemGroupedBackground,
    onSurfaceVariant = p.secondaryLabel,
    error = p.systemRed,
    onError = Color.White,
    errorContainer = p.systemRed.copy(alpha = 0.12f),
    onErrorContainer = p.systemRed,
    outline = p.separatorOpaque,
    outlineVariant = p.separator,
    scrim = Color.Black
)

private fun iosDarkColorScheme(p: IosPalette) = darkColorScheme(
    primary = p.systemBlue,
    onPrimary = Color.White,
    primaryContainer = p.systemBlue,
    onPrimaryContainer = Color.White,
    secondary = p.systemGreen,
    onSecondary = Color.White,
    secondaryContainer = p.systemFill,
    onSecondaryContainer = p.label,
    tertiary = p.systemOrange,
    onTertiary = Color.White,
    tertiaryContainer = p.tertiarySystemFill,
    onTertiaryContainer = p.label,
    background = p.groupedBackground,
    onBackground = p.label,
    surface = p.secondarySystemGroupedBackground,
    onSurface = p.label,
    surfaceVariant = p.tertiarySystemGroupedBackground,
    onSurfaceVariant = p.secondaryLabel,
    error = p.systemRed,
    onError = Color.White,
    errorContainer = p.systemRed.copy(alpha = 0.20f),
    onErrorContainer = p.systemRed,
    outline = p.separatorOpaque,
    outlineVariant = p.separator,
    scrim = Color.Black
)

/** 浅色 / 深色两套 Material 映射（与之前的字段名保持一致）。 */
private val LightColors = iosLightColorScheme(IosLightPalette)
private val DarkColors = iosDarkColorScheme(IosDarkPalette)

/**
 * 应用主题：对外签名与 v0.1 完全一致，MainActivity 的 `SparkBoxTheme { AppRoot(vm) }`
 * 不需要改动。内部额外提供 iOS 令牌色板（[LocalIosPalette]）。
 */
@Composable
fun SparkBoxTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val palette = if (darkTheme) IosDarkPalette else IosLightPalette
    CompositionLocalProvider(LocalIosPalette provides palette) {
        MaterialTheme(
            colorScheme = if (darkTheme) DarkColors else LightColors,
            content = content
        )
    }
}
