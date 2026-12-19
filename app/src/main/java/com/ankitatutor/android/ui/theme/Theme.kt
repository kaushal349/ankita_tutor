package com.ankitatutor.android.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

enum class ThemeMode { SYSTEM, LIGHT, DARK }

enum class AppThemeId(
    val key: String,
    val label: String,
    val emoji: String,
    val modeLabel: String,
    val isDark: Boolean,
    val swatchPrimary: Color,
    val swatchAccent: Color,
) {
    EMERALD_LIGHT("light", "Emerald Studio", "🌿", "Light", false, Color(0xFF0C5B4C), Color(0xFFE8A317)),
    EMERALD_DARK("dark", "Midnight Emerald", "🌙", "Dark", true, Color(0xFF0D1513), Color(0xFF3EC9A7)),
    OCEAN("ocean", "Ocean Indigo", "🌊", "Light", false, Color(0xFF184E9E), Color(0xFF60A5FA)),
    SUNSET("sunset", "Warm Parchment", "🌅", "Light", false, Color(0xFFA8441E), Color(0xFFF59E0B)),
    AMETHYST("amethyst", "Royal Amethyst", "🔮", "Dark", true, Color(0xFF2E1065), Color(0xFFA78BFA)),
    AMOLED("amoled", "AMOLED Pitch", "⚫", "OLED", true, Color(0xFF000000), Color(0xFF22D3EE)),
    ROSE("rose", "Rose Quartz", "🌸", "Light", false, Color(0xFF9F2755), Color(0xFFF472B6)),
    ;

    companion object {
        fun fromKey(raw: String?): AppThemeId =
            entries.firstOrNull { it.key.equals(raw, ignoreCase = true) } ?: EMERALD_LIGHT
    }
}

@Immutable
data class TutorExtendedColors(
    val tealAccent: Color,
    val tealSoft: Color,
    val onTeal: Color,
    val gold: Color,
    val goldContainer: Color,
    val goldInk: Color,
    val rose: Color,
    val onRose: Color,
    val roseContainer: Color,
    val muted: Color,
    val hairline: Color,
    val surface2: Color,
    val heroStart: Color,
    val heroEnd: Color,
    val codeBg: Color,
    val codeInk: Color,
    val isDark: Boolean,
)

private data class ThemeSpec(
    val scheme: ColorScheme,
    val extended: TutorExtendedColors,
)

private val EmeraldLightSpec = ThemeSpec(
    scheme = lightColorScheme(
        primary = TealPrimaryLight,
        onPrimary = Color.White,
        primaryContainer = TealSoftLight,
        onPrimaryContainer = TealPrimaryLight,
        secondary = GoldLight,
        onSecondary = Color(0xFF231A00),
        secondaryContainer = GoldContainerLight,
        onSecondaryContainer = GoldInkLight,
        error = RoseLight,
        onError = Color.White,
        errorContainer = RoseContainerLight,
        onErrorContainer = RoseLight,
        background = BgLight,
        onBackground = InkLight,
        surface = CardLight,
        onSurface = InkLight,
        surfaceVariant = Surface2Light,
        onSurfaceVariant = MutedLight,
        outline = LineLight,
    ),
    extended = TutorExtendedColors(
        tealAccent = TealAccentLight,
        tealSoft = TealSoftLight,
        onTeal = Color.White,
        gold = GoldLight,
        goldContainer = GoldContainerLight,
        goldInk = GoldInkLight,
        rose = RoseLight,
        onRose = Color.White,
        roseContainer = RoseContainerLight,
        muted = MutedLight,
        hairline = LineLight,
        surface2 = Surface2Light,
        heroStart = Color(0xFF0C5B4C),
        heroEnd = Color(0xFF0A2E3A),
        codeBg = CodeBgLight,
        codeInk = CodeInkLight,
        isDark = false,
    ),
)

private val EmeraldDarkSpec = ThemeSpec(
    scheme = darkColorScheme(
        primary = TealPrimaryDark,
        onPrimary = Color(0xFF05221B),
        primaryContainer = TealSoftDark,
        onPrimaryContainer = TealPrimaryDark,
        secondary = GoldDark,
        onSecondary = Color(0xFF231A00),
        secondaryContainer = GoldContainerDark,
        onSecondaryContainer = GoldInkDark,
        error = RoseDark,
        onError = Color(0xFF2A060B),
        errorContainer = RoseContainerDark,
        onErrorContainer = RoseDark,
        background = BgDark,
        onBackground = InkDark,
        surface = CardDark,
        onSurface = InkDark,
        surfaceVariant = Surface2Dark,
        onSurfaceVariant = MutedDark,
        outline = LineDark,
    ),
    extended = TutorExtendedColors(
        tealAccent = TealAccentDark,
        tealSoft = TealSoftDark,
        onTeal = Color(0xFF05221B),
        gold = GoldDark,
        goldContainer = GoldContainerDark,
        goldInk = GoldInkDark,
        rose = RoseDark,
        onRose = Color(0xFF2A060B),
        roseContainer = RoseContainerDark,
        muted = MutedDark,
        hairline = LineDark,
        surface2 = Surface2Dark,
        heroStart = Color(0xFF0F4C3F),
        heroEnd = Color(0xFF0A222B),
        codeBg = CodeBgDark,
        codeInk = CodeInkDark,
        isDark = true,
    ),
)

private val OceanSpec = ThemeSpec(
    scheme = lightColorScheme(
        primary = Color(0xFF184E9E),
        onPrimary = Color.White,
        primaryContainer = Color(0xFFE3EEFF),
        onPrimaryContainer = Color(0xFF184E9E),
        secondary = Color(0xFFE59819),
        onSecondary = Color(0xFF241700),
        secondaryContainer = Color(0xFFFEF4DC),
        onSecondaryContainer = Color(0xFF5E3C00),
        error = Color(0xFFC23850),
        onError = Color.White,
        errorContainer = Color(0xFFFDE4E9),
        onErrorContainer = Color(0xFFC23850),
        background = Color(0xFFF2F6FC),
        onBackground = Color(0xFF10203A),
        surface = Color.White,
        onSurface = Color(0xFF10203A),
        surfaceVariant = Color(0xFFE7EFFA),
        onSurfaceVariant = Color(0xFF516582),
        outline = Color(0xFFD5E1F2),
    ),
    extended = TutorExtendedColors(
        tealAccent = Color(0xFF2563EB),
        tealSoft = Color(0xFFE3EEFF),
        onTeal = Color.White,
        gold = Color(0xFFE59819),
        goldContainer = Color(0xFFFEF4DC),
        goldInk = Color(0xFF5E3C00),
        rose = Color(0xFFC23850),
        onRose = Color.White,
        roseContainer = Color(0xFFFDE4E9),
        muted = Color(0xFF516582),
        hairline = Color(0xFFD5E1F2),
        surface2 = Color(0xFFE7EFFA),
        heroStart = Color(0xFF184E9E),
        heroEnd = Color(0xFF0C234A),
        codeBg = Color(0xFF0C182C),
        codeInk = Color(0xFFEDF4FF),
        isDark = false,
    ),
)

private val SunsetSpec = ThemeSpec(
    scheme = lightColorScheme(
        primary = Color(0xFFA8441E),
        onPrimary = Color.White,
        primaryContainer = Color(0xFFFAE7DC),
        onPrimaryContainer = Color(0xFFA8441E),
        secondary = Color(0xFFD98B14),
        onSecondary = Color(0xFF261600),
        secondaryContainer = Color(0xFFFDF0D5),
        onSecondaryContainer = Color(0xFF5C3700),
        error = Color(0xFFB53042),
        onError = Color.White,
        errorContainer = Color(0xFFFBE2E5),
        onErrorContainer = Color(0xFFB53042),
        background = Color(0xFFFBF6EF),
        onBackground = Color(0xFF2B1E14),
        surface = Color(0xFFFFFDF9),
        onSurface = Color(0xFF2B1E14),
        surfaceVariant = Color(0xFFF5EADB),
        onSurfaceVariant = Color(0xFF735D4B),
        outline = Color(0xFFE9DAC7),
    ),
    extended = TutorExtendedColors(
        tealAccent = Color(0xFFC85A2B),
        tealSoft = Color(0xFFFAE7DC),
        onTeal = Color.White,
        gold = Color(0xFFD98B14),
        goldContainer = Color(0xFFFDF0D5),
        goldInk = Color(0xFF5C3700),
        rose = Color(0xFFB53042),
        onRose = Color.White,
        roseContainer = Color(0xFFFBE2E5),
        muted = Color(0xFF735D4B),
        hairline = Color(0xFFE9DAC7),
        surface2 = Color(0xFFF5EADB),
        heroStart = Color(0xFF9A3A18),
        heroEnd = Color(0xFF3F1912),
        codeBg = Color(0xFF22150E),
        codeInk = Color(0xFFFFF4E8),
        isDark = false,
    ),
)

private val AmethystSpec = ThemeSpec(
    scheme = darkColorScheme(
        primary = Color(0xFFA78BFA),
        onPrimary = Color(0xFF130B24),
        primaryContainer = Color(0xFF282144),
        onPrimaryContainer = Color(0xFFA78BFA),
        secondary = Color(0xFFF5C249),
        onSecondary = Color(0xFF211700),
        secondaryContainer = Color(0xFF352A12),
        onSecondaryContainer = Color(0xFFFCE093),
        error = Color(0xFFFB7185),
        onError = Color(0xFF29060D),
        errorContainer = Color(0xFF3E1A27),
        onErrorContainer = Color(0xFFFB7185),
        background = Color(0xFF110E1C),
        onBackground = Color(0xFFF0ECFF),
        surface = Color(0xFF1B172B),
        onSurface = Color(0xFFF0ECFF),
        surfaceVariant = Color(0xFF241F38),
        onSurfaceVariant = Color(0xFFA79EC7),
        outline = Color(0xFF322B4D),
    ),
    extended = TutorExtendedColors(
        tealAccent = Color(0xFF8B5CF6),
        tealSoft = Color(0xFF282144),
        onTeal = Color(0xFF130B24),
        gold = Color(0xFFF5C249),
        goldContainer = Color(0xFF352A12),
        goldInk = Color(0xFFFCE093),
        rose = Color(0xFFFB7185),
        onRose = Color(0xFF29060D),
        roseContainer = Color(0xFF3E1A27),
        muted = Color(0xFFA79EC7),
        hairline = Color(0xFF322B4D),
        surface2 = Color(0xFF241F38),
        heroStart = Color(0xFF4C1D95),
        heroEnd = Color(0xFF1E1B4B),
        codeBg = Color(0xFF0C0916),
        codeInk = Color(0xFFF3EFFF),
        isDark = true,
    ),
)

private val AmoledSpec = ThemeSpec(
    scheme = darkColorScheme(
        primary = Color(0xFF22D3EE),
        onPrimary = Color(0xFF031C21),
        primaryContainer = Color(0xFF0D262C),
        onPrimaryContainer = Color(0xFF22D3EE),
        secondary = Color(0xFFFBBF24),
        onSecondary = Color(0xFF1E1500),
        secondaryContainer = Color(0xFF2C2209),
        onSecondaryContainer = Color(0xFFFDE68A),
        error = Color(0xFFFB7185),
        onError = Color(0xFF29060D),
        errorContainer = Color(0xFF32141B),
        onErrorContainer = Color(0xFFFB7185),
        background = Color(0xFF000000),
        onBackground = Color(0xFFF4F7FA),
        surface = Color(0xFF0E0F12),
        onSurface = Color(0xFFF4F7FA),
        surfaceVariant = Color(0xFF17191F),
        onSurfaceVariant = Color(0xFF9AA3B2),
        outline = Color(0xFF232730),
    ),
    extended = TutorExtendedColors(
        tealAccent = Color(0xFF06B6D4),
        tealSoft = Color(0xFF0D262C),
        onTeal = Color(0xFF031C21),
        gold = Color(0xFFFBBF24),
        goldContainer = Color(0xFF2C2209),
        goldInk = Color(0xFFFDE68A),
        rose = Color(0xFFFB7185),
        onRose = Color(0xFF29060D),
        roseContainer = Color(0xFF32141B),
        muted = Color(0xFF9AA3B2),
        hairline = Color(0xFF232730),
        surface2 = Color(0xFF17191F),
        heroStart = Color(0xFF0B2B34),
        heroEnd = Color(0xFF040B10),
        codeBg = Color(0xFF000000),
        codeInk = Color(0xFFECFEFF),
        isDark = true,
    ),
)

private val RoseSpec = ThemeSpec(
    scheme = lightColorScheme(
        primary = Color(0xFF9F2755),
        onPrimary = Color.White,
        primaryContainer = Color(0xFFFCE7EF),
        onPrimaryContainer = Color(0xFF9F2755),
        secondary = Color(0xFFD98A16),
        onSecondary = Color(0xFF241600),
        secondaryContainer = Color(0xFFFDF2D7),
        onSecondaryContainer = Color(0xFF5C3800),
        error = Color(0xFFBE123C),
        onError = Color.White,
        errorContainer = Color(0xFFFFE4E8),
        onErrorContainer = Color(0xFFBE123C),
        background = Color(0xFFFDF5F7),
        onBackground = Color(0xFF2D1620),
        surface = Color.White,
        onSurface = Color(0xFF2D1620),
        surfaceVariant = Color(0xFFF8E9EE),
        onSurfaceVariant = Color(0xFF7A5665),
        outline = Color(0xFFECD4DC),
    ),
    extended = TutorExtendedColors(
        tealAccent = Color(0xFFBE185D),
        tealSoft = Color(0xFFFCE7EF),
        onTeal = Color.White,
        gold = Color(0xFFD98A16),
        goldContainer = Color(0xFFFDF2D7),
        goldInk = Color(0xFF5C3800),
        rose = Color(0xFFBE123C),
        onRose = Color.White,
        roseContainer = Color(0xFFFFE4E8),
        muted = Color(0xFF7A5665),
        hairline = Color(0xFFECD4DC),
        surface2 = Color(0xFFF8E9EE),
        heroStart = Color(0xFF9F2755),
        heroEnd = Color(0xFF441029),
        codeBg = Color(0xFF220E17),
        codeInk = Color(0xFFFFF0F5),
        isDark = false,
    ),
)

val LocalTutorColors = staticCompositionLocalOf { EmeraldLightSpec.extended }

@Composable
fun AnkitaTutorTheme(
    appTheme: AppThemeId = AppThemeId.EMERALD_LIGHT,
    content: @Composable () -> Unit,
) {
    val spec = when (appTheme) {
        AppThemeId.EMERALD_LIGHT -> EmeraldLightSpec
        AppThemeId.EMERALD_DARK -> EmeraldDarkSpec
        AppThemeId.OCEAN -> OceanSpec
        AppThemeId.SUNSET -> SunsetSpec
        AppThemeId.AMETHYST -> AmethystSpec
        AppThemeId.AMOLED -> AmoledSpec
        AppThemeId.ROSE -> RoseSpec
    }
    CompositionLocalProvider(LocalTutorColors provides spec.extended) {
        MaterialTheme(
            colorScheme = spec.scheme,
            typography = TutorTypography,
            content = content,
        )
    }
}

@Composable
fun AnkitaTutorTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    content: @Composable () -> Unit,
) {
    val resolved = when (themeMode) {
        ThemeMode.SYSTEM -> if (isSystemInDarkTheme()) AppThemeId.EMERALD_DARK else AppThemeId.EMERALD_LIGHT
        ThemeMode.LIGHT -> AppThemeId.EMERALD_LIGHT
        ThemeMode.DARK -> AppThemeId.EMERALD_DARK
    }
    AnkitaTutorTheme(appTheme = resolved, content = content)
}

object TutorTheme {
    val colors: TutorExtendedColors
        @Composable get() = LocalTutorColors.current
}
