package com.vozreader.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.isSpecified
import com.vozreader.data.local.ThemeMode

private val VozBluePrimaryLight = Color(0xFF1E56A0)
private val VozBlueSecondaryLight = Color(0xFF3E6B9C)
private val VozOrangeAccentLight = Color(0xFFD96B27)

private val LightColorScheme = lightColorScheme(
    primary = VozBluePrimaryLight,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFD6E3FF),
    onPrimaryContainer = Color(0xFF001B3E),
    secondary = VozBlueSecondaryLight,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFD8E6F7),
    onSecondaryContainer = Color(0xFF0F2740),
    tertiary = VozOrangeAccentLight,
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFFFDCC8),
    onTertiaryContainer = Color(0xFF3A1600),
    background = Color(0xFFF6F7F9),
    onBackground = Color(0xFF1A1C1E),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF1A1C1E),
    surfaceVariant = Color(0xFFE7ECF2),
    onSurfaceVariant = Color(0xFF434850),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF3F5F8),
    surfaceContainer = Color(0xFFEDF0F4),
    surfaceContainerHigh = Color(0xFFE5E9EF),
    outline = Color(0xFF74787F),
    outlineVariant = Color(0xFFD2D7DF),
)

private val DarkColorScheme = darkColorScheme(
    primary = Color(0xFF8AB4F8),
    onPrimary = Color(0xFF002F65),
    primaryContainer = Color(0xFF13427C),
    onPrimaryContainer = Color(0xFFD6E3FF),
    secondary = Color(0xFFA7C7E7),
    onSecondary = Color(0xFF10304D),
    secondaryContainer = Color(0xFF284766),
    onSecondaryContainer = Color(0xFFD8E6F7),
    tertiary = Color(0xFFFFB68B),
    onTertiary = Color(0xFF552100),
    tertiaryContainer = Color(0xFF773205),
    onTertiaryContainer = Color(0xFFFFDCC8),
    background = Color(0xFF121417),
    onBackground = Color(0xFFE3E6EB),
    surface = Color(0xFF191C21),
    onSurface = Color(0xFFE3E6EB),
    surfaceVariant = Color(0xFF252A32),
    onSurfaceVariant = Color(0xFFBDC3CC),
    surfaceContainerLowest = Color(0xFF0E1013),
    surfaceContainerLow = Color(0xFF16191E),
    surfaceContainer = Color(0xFF1D2127),
    surfaceContainerHigh = Color(0xFF262B33),
    outline = Color(0xFF8A9099),
    outlineVariant = Color(0xFF343A44),
)

private val AmoledColorScheme = DarkColorScheme.copy(
    background = Color.Black,
    surface = Color.Black,
    surfaceContainerLowest = Color.Black,
    surfaceContainerLow = Color(0xFF08090B),
    surfaceContainer = Color(0xFF101216),
    surfaceContainerHigh = Color(0xFF181B20),
    surfaceVariant = Color(0xFF171A1F),
    outlineVariant = Color(0xFF262A32),
)

val LocalVozFontScale = staticCompositionLocalOf { 1.0f }

private fun TextUnit.scaleBy(factor: Float): TextUnit =
    if (isSpecified) this * factor else this

private fun TextStyle.scaleBy(factor: Float): TextStyle = copy(
    fontSize = fontSize.scaleBy(factor),
    lineHeight = lineHeight.scaleBy(factor),
)

private fun scaledTypography(base: Typography, scale: Float): Typography {
    if (scale == 1.0f) return base
    return Typography(
        displayLarge = base.displayLarge.scaleBy(scale),
        displayMedium = base.displayMedium.scaleBy(scale),
        displaySmall = base.displaySmall.scaleBy(scale),
        headlineLarge = base.headlineLarge.scaleBy(scale),
        headlineMedium = base.headlineMedium.scaleBy(scale),
        headlineSmall = base.headlineSmall.scaleBy(scale),
        titleLarge = base.titleLarge.scaleBy(scale),
        titleMedium = base.titleMedium.scaleBy(scale),
        titleSmall = base.titleSmall.scaleBy(scale),
        bodyLarge = base.bodyLarge.scaleBy(scale),
        bodyMedium = base.bodyMedium.scaleBy(scale),
        bodySmall = base.bodySmall.scaleBy(scale),
        labelLarge = base.labelLarge.scaleBy(scale),
        labelMedium = base.labelMedium.scaleBy(scale),
        labelSmall = base.labelSmall.scaleBy(scale),
    )
}

@Composable
fun VozReaderTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    fontScale: Float = 1.0f,
    content: @Composable () -> Unit,
) {
    val systemDark = isSystemInDarkTheme()
    val colorScheme = when (themeMode) {
        ThemeMode.LIGHT -> LightColorScheme
        ThemeMode.DARK -> DarkColorScheme
        ThemeMode.AMOLED -> AmoledColorScheme
        ThemeMode.SYSTEM -> if (systemDark) DarkColorScheme else LightColorScheme
    }
    val typography = scaledTypography(MaterialTheme.typography, fontScale)

    CompositionLocalProvider(LocalVozFontScale provides fontScale) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = typography,
            content = content,
        )
    }
}
