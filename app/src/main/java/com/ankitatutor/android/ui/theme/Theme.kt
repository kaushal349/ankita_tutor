package com.ankitatutor.android.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

enum class ThemeMode { SYSTEM, LIGHT, DARK }

@Immutable
data class TutorExtendedColors(
    val tealAccent: Color,
    val tealSoft: Color,
    val gold: Color,
    val goldContainer: Color,
    val goldInk: Color,
    val rose: Color,
    val roseContainer: Color,
    val muted: Color,
    val hairline: Color,
    val codeBg: Color,
    val codeInk: Color,
)

private val LightExtended = TutorExtendedColors(
    tealAccent = TealAccentLight,
    tealSoft = TealSoftLight,
    gold = GoldLight,
    goldContainer = GoldContainerLight,
    goldInk = GoldInkLight,
    rose = RoseLight,
    roseContainer = RoseContainerLight,
    muted = MutedLight,
    hairline = LineLight,
    codeBg = CodeBgLight,
    codeInk = CodeInkLight,
)

private val DarkExtended = TutorExtendedColors(
    tealAccent = TealAccentDark,
    tealSoft = TealSoftDark,
    gold = GoldDark,
    goldContainer = GoldContainerDark,
    goldInk = GoldInkDark,
    rose = RoseDark,
    roseContainer = RoseContainerDark,
    muted = MutedDark,
    hairline = LineDark,
    codeBg = CodeBgDark,
    codeInk = CodeInkDark,
)

val LocalTutorColors = staticCompositionLocalOf { LightExtended }

private val LightColorScheme = lightColorScheme(
    primary = TealPrimaryLight,
    onPrimary = Color.White,
    primaryContainer = TealSoftLight,
    onPrimaryContainer = TealPrimaryLight,
    secondary = GoldLight,
    onSecondary = GoldInkLight,
    secondaryContainer = GoldContainerLight,
    onSecondaryContainer = Color(0xFF7A5600),
    error = RoseLight,
    onError = Color.White,
    errorContainer = RoseContainerLight,
    onErrorContainer = RoseLight,
    background = BgLight,
    onBackground = InkLight,
    surface = CardLight,
    onSurface = InkLight,
    surfaceVariant = TealSoftLight,
    onSurfaceVariant = MutedLight,
    outline = LineLight,
)

private val DarkColorScheme = darkColorScheme(
    primary = TealPrimaryDark,
    onPrimary = Color(0xFF06231C),
    primaryContainer = TealSoftDark,
    onPrimaryContainer = TealPrimaryDark,
    secondary = GoldDark,
    onSecondary = GoldInkDark,
    secondaryContainer = GoldContainerDark,
    onSecondaryContainer = GoldDark,
    error = RoseDark,
    onError = Color(0xFF2B0B10),
    errorContainer = RoseContainerDark,
    onErrorContainer = RoseDark,
    background = BgDark,
    onBackground = InkDark,
    surface = CardDark,
    onSurface = InkDark,
    surfaceVariant = TealSoftDark,
    onSurfaceVariant = MutedDark,
    outline = LineDark,
)

@Composable
fun AnkitaTutorTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    content: @Composable () -> Unit,
) {
    val darkTheme = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    val scheme = if (darkTheme) DarkColorScheme else LightColorScheme
    val extended = if (darkTheme) DarkExtended else LightExtended

    CompositionLocalProvider(LocalTutorColors provides extended) {
        MaterialTheme(
            colorScheme = scheme,
            typography = TutorTypography,
            content = content,
        )
    }
}

object TutorTheme {
    val colors: TutorExtendedColors
        @Composable get() = LocalTutorColors.current
}
