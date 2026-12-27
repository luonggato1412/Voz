package com.vozreader.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.isSpecified
import com.vozreader.data.local.ThemeMode

@Immutable
data class VozExtendedColors(
    val headerBg: Color,
    val headerDarkPill: Color,
    val onHeader: Color,
    val sectionBarBg: Color,
    val onSectionBar: Color,
    val forumTitleText: Color,
    val stickyTitleText: Color,
    val prefixAccent: Color,
    val metaText: Color,
    val fabContainer: Color,
    val onFab: Color,
)

private val LightVozColors = VozExtendedColors(
    headerBg = Color(0xFF3D557E),
    headerDarkPill = Color(0xFF2E4368),
    onHeader = Color.White,
    sectionBarBg = Color(0xFF3D557E),
    onSectionBar = Color.White,
    forumTitleText = Color(0xFF2B3E5E),
    stickyTitleText = Color(0xFFC62828),
    prefixAccent = Color(0xFFC62828),
    metaText = Color(0xFF5A6270),
    fabContainer = Color(0xFF3D557E),
    onFab = Color.White,
)

private val DarkVozColors = VozExtendedColors(
    headerBg = Color(0xFF22314A),
    headerDarkPill = Color(0xFF172235),
    onHeader = Color(0xFFEBF0F7),
    sectionBarBg = Color(0xFF243550),
    onSectionBar = Color(0xFFEBF0F7),
    forumTitleText = Color(0xFFD6E2F5),
    stickyTitleText = Color(0xFFEF6C6C),
    prefixAccent = Color(0xFFEF6C6C),
    metaText = Color(0xFF9EA7B5),
    fabContainer = Color(0xFF3D557E),
    onFab = Color.White,
)

private val AmoledVozColors = DarkVozColors.copy(
    headerBg = Color(0xFF141F30),
    headerDarkPill = Color(0xFF0A101A),
    sectionBarBg = Color(0xFF162235),
    fabContainer = Color(0xFF2F456B),
)

private val LightColorScheme = lightColorScheme(
    primary = Color(0xFF3D557E),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFD8E3F6),
    onPrimaryContainer = Color(0xFF102544),
    secondary = Color(0xFF50678D),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFE3EAF5),
    onSecondaryContainer = Color(0xFF172B47),
    tertiary = Color(0xFFC62828),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFFFDAD6),
    onTertiaryContainer = Color(0xFF410002),
    background = Color(0xFFFFFFFF),
    onBackground = Color(0xFF1C2331),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF1C2331),
    surfaceVariant = Color(0xFFEEF1F6),
    onSurfaceVariant = Color(0xFF545D6B),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF7F8FA),
    surfaceContainer = Color(0xFFF0F2F6),
    surfaceContainerHigh = Color(0xFFE7EBF1),
    outline = Color(0xFF7B8391),
    outlineVariant = Color(0xFFDDE2EA),
)

private val DarkColorScheme = darkColorScheme(
    primary = Color(0xFF8DB1EC),
    onPrimary = Color(0xFF0B2547),
    primaryContainer = Color(0xFF23395B),
    onPrimaryContainer = Color(0xFFD8E3F6),
    secondary = Color(0xFFA7C0E3),
    onSecondary = Color(0xFF122844),
    secondaryContainer = Color(0xFF263B59),
    onSecondaryContainer = Color(0xFFDCE7F7),
    tertiary = Color(0xFFEF6C6C),
    onTertiary = Color(0xFF4B0909),
    tertiaryContainer = Color(0xFF6B1818),
    onTertiaryContainer = Color(0xFFFFDAD6),
    background = Color(0xFF12151A),
    onBackground = Color(0xFFE3E7EE),
    surface = Color(0xFF181C22),
    onSurface = Color(0xFFE3E7EE),
    surfaceVariant = Color(0xFF232933),
    onSurfaceVariant = Color(0xFFB3BCC9),
    surfaceContainerLowest = Color(0xFF0F1115),
    surfaceContainerLow = Color(0xFF161A20),
    surfaceContainer = Color(0xFF1D222A),
    surfaceContainerHigh = Color(0xFF262C36),
    outline = Color(0xFF838C9A),
    outlineVariant = Color(0xFF2E3542),
)

private val AmoledColorScheme = DarkColorScheme.copy(
    background = Color.Black,
    surface = Color.Black,
    surfaceContainerLowest = Color.Black,
    surfaceContainerLow = Color(0xFF07090D),
    surfaceContainer = Color(0xFF0E1218),
    surfaceContainerHigh = Color(0xFF161B24),
    surfaceVariant = Color(0xFF141820),
    outlineVariant = Color(0xFF222833),
)

val LocalVozFontScale = staticCompositionLocalOf { 1.0f }
val LocalVozColors = staticCompositionLocalOf { LightVozColors }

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
    val (colorScheme, vozColors) = when (themeMode) {
        ThemeMode.LIGHT -> LightColorScheme to LightVozColors
        ThemeMode.DARK -> DarkColorScheme to DarkVozColors
        ThemeMode.AMOLED -> AmoledColorScheme to AmoledVozColors
        ThemeMode.SYSTEM -> if (systemDark) {
            DarkColorScheme to DarkVozColors
        } else {
            LightColorScheme to LightVozColors
        }
    }
    val typography = scaledTypography(MaterialTheme.typography, fontScale)

    CompositionLocalProvider(
        LocalVozFontScale provides fontScale,
        LocalVozColors provides vozColors,
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = typography,
            content = content,
        )
    }
}
