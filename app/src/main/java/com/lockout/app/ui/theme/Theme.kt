package com.lockout.app.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.lockout.app.R
import com.lockout.app.data.prefs.CardBorderStyle
import com.lockout.app.data.prefs.CardCornerStyle
import com.lockout.app.data.prefs.ThemeMode
import com.lockout.app.data.prefs.ThemePreset

// Core Accent Constants (shared across charts, bars & Lock/Pause gradients)
val ElectricBg = Color(0xFF07080F)
val ElectricCard = Color(0xFF121423)
val ElectricBorder = Color(0xFF23263E)
val ElectricTrack = Color(0xFF1C1F33)
val ElectricText = Color(0xFFF4F6FF)
val ElectricMuted = Color(0xFF9499BA)

val ElectricLime = Color(0xFFC6FF3D)
val ElectricViolet = Color(0xFF7A6BFF)
val ElectricLockTop = Color(0xFF0A0B18)
val ElectricLockMid = Color(0xFF181448)
val ElectricLockViolet = Color(0xFF2C2178)
val ElectricCoral = Color(0xFFFF8A65)
val ElectricCyan = Color(0xFF3DD6F5)
val ElectricAmber = Color(0xFFFFB84D)
val ElectricLocked = Color(0xFFFF5C72)

// Matching Light Palette defaults
val ElectricLightBg = Color(0xFFF4F5FF)
val ElectricLightCard = Color(0xFFFFFFFF)
val ElectricLightBorder = Color(0xFFDCDFF2)
val ElectricLightTrack = Color(0xFFE6E8F7)
val ElectricLightText = Color(0xFF101223)
val ElectricLightMuted = Color(0xFF5D6182)
val ElectricLightAccent = Color(0xFF4B3BD1)

val QuietMint = ElectricLime
val QuietWarning = ElectricAmber
val QuietLocked = ElectricLocked

val QuietRingPalette = listOf(
    ElectricLime,
    ElectricCyan,
    ElectricAmber,
    ElectricViolet,
    ElectricLocked,
    ElectricTrack
)

@Immutable
data class ThemePaletteSpec(
    val preset: ThemePreset,
    val description: String,
    val darkBg: Color,
    val darkCard: Color,
    val darkBorder: Color,
    val darkTrack: Color,
    val darkText: Color,
    val darkMuted: Color,
    val darkPrimaryArgb: Long,
    val darkSecondary: Color,
    val darkTertiary: Color,
    val lockTop: Color,
    val lockMid: Color,
    val lockViolet: Color,
    val lightBg: Color,
    val lightCard: Color,
    val lightBorder: Color,
    val lightTrack: Color,
    val lightText: Color,
    val lightMuted: Color,
    val lightPrimaryArgb: Long,
    val lightSecondary: Color,
    val ringColors: List<Color>
)

@Immutable
data class LockOutAppearanceState(
    val preset: ThemePreset = ThemePreset.ELECTRIC_LIME,
    val borderStyle: CardBorderStyle = CardBorderStyle.HAIRLINE,
    val cornerStyle: CardCornerStyle = CardCornerStyle.STANDARD,
    val ringPalette: List<Color> = QuietRingPalette,
    val lockTop: Color = ElectricLockTop,
    val lockMid: Color = ElectricLockMid,
    val lockBottom: Color = ElectricLockViolet
)

val LocalLockOutAppearance = staticCompositionLocalOf { LockOutAppearanceState() }
val LocalUse24HourClock = staticCompositionLocalOf { false }

fun themeSpecFor(preset: ThemePreset): ThemePaletteSpec = when (preset) {
    ThemePreset.ELECTRIC_LIME -> ThemePaletteSpec(
        preset = preset,
        description = "Obsidian & neon lime",
        darkBg = Color(0xFF07080F),
        darkCard = Color(0xFF121423),
        darkBorder = Color(0xFF23263E),
        darkTrack = Color(0xFF1C1F33),
        darkText = Color(0xFFF4F6FF),
        darkMuted = Color(0xFF9499BA),
        darkPrimaryArgb = 0xFFC6FF3DL,
        darkSecondary = Color(0xFF7A6BFF),
        darkTertiary = Color(0xFF3DD6F5),
        lockTop = Color(0xFF0A0B18),
        lockMid = Color(0xFF181448),
        lockViolet = Color(0xFF2C2178),
        lightBg = Color(0xFFF4F5FF),
        lightCard = Color(0xFFFFFFFF),
        lightBorder = Color(0xFFDCDFF2),
        lightTrack = Color(0xFFE6E8F7),
        lightText = Color(0xFF101223),
        lightMuted = Color(0xFF5D6182),
        lightPrimaryArgb = 0xFF4B3BD1L,
        lightSecondary = Color(0xFF7A6BFF),
        ringColors = listOf(Color(0xFFC6FF3D), Color(0xFF3DD6F5), Color(0xFFFFB84D), Color(0xFF7A6BFF))
    )
    ThemePreset.NEON_VIOLET -> ThemePaletteSpec(
        preset = preset,
        description = "Midnight indigo & violet glow",
        darkBg = Color(0xFF080713),
        darkCard = Color(0xFF141129),
        darkBorder = Color(0xFF2B2552),
        darkTrack = Color(0xFF201B40),
        darkText = Color(0xFFF4F2FF),
        darkMuted = Color(0xFFA09AC7),
        darkPrimaryArgb = 0xFF9D8CFFL,
        darkSecondary = Color(0xFF3DD6F5),
        darkTertiary = Color(0xFFFF6EC7),
        lockTop = Color(0xFF0B071C),
        lockMid = Color(0xFF21154D),
        lockViolet = Color(0xFF3D2185),
        lightBg = Color(0xFFF6F3FF),
        lightCard = Color(0xFFFFFFFF),
        lightBorder = Color(0xFFDED6FA),
        lightTrack = Color(0xFFECE6FF),
        lightText = Color(0xFF140F2D),
        lightMuted = Color(0xFF60588C),
        lightPrimaryArgb = 0xFF6246EAL,
        lightSecondary = Color(0xFF0EA5E9),
        ringColors = listOf(Color(0xFF9D8CFF), Color(0xFF3DD6F5), Color(0xFFFF6EC7), Color(0xFFFFB84D))
    )
    ThemePreset.SOLAR_EMBER -> ThemePaletteSpec(
        preset = preset,
        description = "Volcanic dark & blaze amber",
        darkBg = Color(0xFF110907),
        darkCard = Color(0xFF1C120E),
        darkBorder = Color(0xFF3B241C),
        darkTrack = Color(0xFF2B1B15),
        darkText = Color(0xFFFFF5F0),
        darkMuted = Color(0xFFB89B90),
        darkPrimaryArgb = 0xFFFF7849L,
        darkSecondary = Color(0xFFFFB84D),
        darkTertiary = Color(0xFFFF5C72),
        lockTop = Color(0xFF160A07),
        lockMid = Color(0xFF38160E),
        lockViolet = Color(0xFF612614),
        lightBg = Color(0xFFFFF6F2),
        lightCard = Color(0xFFFFFFFF),
        lightBorder = Color(0xFFF5DDD2),
        lightTrack = Color(0xFFFFEAE0),
        lightText = Color(0xFF28120B),
        lightMuted = Color(0xFF7B5649),
        lightPrimaryArgb = 0xFFD9481EL,
        lightSecondary = Color(0xFFF59E0B),
        ringColors = listOf(Color(0xFFFF7849), Color(0xFFFFB84D), Color(0xFFFF5C72), Color(0xFF3DD6F5))
    )
    ThemePreset.OCEAN_CYAN -> ThemePaletteSpec(
        preset = preset,
        description = "Deep abyss & aqua frost",
        darkBg = Color(0xFF050C12),
        darkCard = Color(0xFF0D1924),
        darkBorder = Color(0xFF1B3246),
        darkTrack = Color(0xFF132433),
        darkText = Color(0xFFEFF9FF),
        darkMuted = Color(0xFF88A9BE),
        darkPrimaryArgb = 0xFF3DD6F5L,
        darkSecondary = Color(0xFF43F0B5),
        darkTertiary = Color(0xFF7A8BFF),
        lockTop = Color(0xFF050F18),
        lockMid = Color(0xFF0C2538),
        lockViolet = Color(0xFF123E5C),
        lightBg = Color(0xFFEFF9FC),
        lightCard = Color(0xFFFFFFFF),
        lightBorder = Color(0xFFCBE7F2),
        lightTrack = Color(0xFFDFF2F9),
        lightText = Color(0xFF082030),
        lightMuted = Color(0xFF496B80),
        lightPrimaryArgb = 0xFF0284C7L,
        lightSecondary = Color(0xFF0D9488),
        ringColors = listOf(Color(0xFF3DD6F5), Color(0xFF43F0B5), Color(0xFF7A8BFF), Color(0xFFFFB84D))
    )
    ThemePreset.ROSE_PULSE -> ThemePaletteSpec(
        preset = preset,
        description = "Velvet plum & neon rose",
        darkBg = Color(0xFF11070E),
        darkCard = Color(0xFF1D1019),
        darkBorder = Color(0xFF3C2034),
        darkTrack = Color(0xFF2B1726),
        darkText = Color(0xFFFFF2F9),
        darkMuted = Color(0xFFBA91AE),
        darkPrimaryArgb = 0xFFFF5CA8L,
        darkSecondary = Color(0xFFA78BFA),
        darkTertiary = Color(0xFFFFB84D),
        lockTop = Color(0xFF160711),
        lockMid = Color(0xFF3B122C),
        lockViolet = Color(0xFF631B47),
        lightBg = Color(0xFFFFF3F8),
        lightCard = Color(0xFFFFFFFF),
        lightBorder = Color(0xFFF5D4E3),
        lightTrack = Color(0xFFFFE4F0),
        lightText = Color(0xFF2A0C1D),
        lightMuted = Color(0xFF7D4E68),
        lightPrimaryArgb = 0xFFDB2777L,
        lightSecondary = Color(0xFF7C3AED),
        ringColors = listOf(Color(0xFFFF5CA8), Color(0xFFA78BFA), Color(0xFFFFB84D), Color(0xFF3DD6F5))
    )
    ThemePreset.OLED_MONO -> ThemePaletteSpec(
        preset = preset,
        description = "Pure black OLED & frost",
        darkBg = Color(0xFF000000),
        darkCard = Color(0xFF0E0E12),
        darkBorder = Color(0xFF272730),
        darkTrack = Color(0xFF1B1B22),
        darkText = Color(0xFFF8F8FA),
        darkMuted = Color(0xFF9898A6),
        darkPrimaryArgb = 0xFFF4F5FFL,
        darkSecondary = Color(0xFF7CE7B2),
        darkTertiary = Color(0xFF9499BA),
        lockTop = Color(0xFF000000),
        lockMid = Color(0xFF111117),
        lockViolet = Color(0xFF1F1F2B),
        lightBg = Color(0xFFF7F7F9),
        lightCard = Color(0xFFFFFFFF),
        lightBorder = Color(0xFFDCDCE2),
        lightTrack = Color(0xFFEBEBF0),
        lightText = Color(0xFF111116),
        lightMuted = Color(0xFF5D5D6C),
        lightPrimaryArgb = 0xFF18181BL,
        lightSecondary = Color(0xFF2563EB),
        ringColors = listOf(Color(0xFFF4F5FF), Color(0xFF7CE7B2), Color(0xFF3DD6F5), Color(0xFFFFB84D))
    )
}

val SpaceGrotesk = FontFamily(
    Font(R.font.space_grotesk_regular, FontWeight.Normal),
    Font(R.font.space_grotesk_medium, FontWeight.Medium),
    Font(R.font.space_grotesk_bold, FontWeight.Bold)
)

private val ElectricTypography = Typography(
    displayLarge = TextStyle(fontFamily = SpaceGrotesk, fontSize = 52.sp, lineHeight = 58.sp, fontWeight = FontWeight.Bold),
    headlineMedium = TextStyle(fontFamily = SpaceGrotesk, fontSize = 24.sp, lineHeight = 30.sp, fontWeight = FontWeight.Bold),
    titleLarge = TextStyle(fontFamily = SpaceGrotesk, fontSize = 20.sp, lineHeight = 26.sp, fontWeight = FontWeight.Bold),
    titleMedium = TextStyle(fontFamily = SpaceGrotesk, fontSize = 17.sp, lineHeight = 23.sp, fontWeight = FontWeight.Medium),
    bodyLarge = TextStyle(fontFamily = SpaceGrotesk, fontSize = 16.sp, lineHeight = 23.sp),
    bodyMedium = TextStyle(fontFamily = SpaceGrotesk, fontSize = 15.sp, lineHeight = 21.sp),
    bodySmall = TextStyle(fontFamily = SpaceGrotesk, fontSize = 13.sp, lineHeight = 18.sp),
    labelLarge = TextStyle(fontFamily = SpaceGrotesk, fontSize = 15.sp, lineHeight = 19.sp, fontWeight = FontWeight.Bold),
    labelMedium = TextStyle(fontFamily = SpaceGrotesk, fontSize = 13.sp, lineHeight = 17.sp, fontWeight = FontWeight.Medium)
)

fun contrastOn(background: Color, darkFallback: Color = Color(0xFF0A0B14), lightFallback: Color = Color.White): Color =
    if (background.luminance() > 0.42f) darkFallback else lightFallback

private fun resolveLightReadableAccent(rawArgb: Long, spec: ThemePaletteSpec): Color {
    return when (rawArgb) {
        spec.darkPrimaryArgb -> Color(spec.lightPrimaryArgb)
        0xFFC6FF3DL, 0xFFC8FF4DL -> Color(0xFF4B830DL)
        0xFF9D8CFFL -> Color(0xFF6246EAL)
        0xFFFF7849L -> Color(0xFFD9481EL)
        0xFF3DD6F5L -> Color(0xFF0284C7L)
        0xFFFF5CA8L -> Color(0xFFDB2777L)
        0xFFFFB84DL -> Color(0xFFB45309L)
        0xFFF4F5FFL -> Color(0xFF18181BL)
        else -> {
            val raw = Color(rawArgb)
            if (raw.luminance() > 0.45f) Color(spec.lightPrimaryArgb) else raw
        }
    }
}

@Composable
fun LockOutTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    dynamicColor: Boolean = false,
    accentColorArgb: Long = 0xFFC6FF3DL,
    themePreset: ThemePreset = ThemePreset.ELECTRIC_LIME,
    cardBorderStyle: CardBorderStyle = CardBorderStyle.HAIRLINE,
    cardCornerStyle: CardCornerStyle = CardCornerStyle.STANDARD,
    use24HourClock: Boolean = false,
    content: @Composable () -> Unit
) {
    val context = LocalContext.current
    val darkTheme = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }

    val spec = themeSpecFor(themePreset)
    val isLegacyDefault = accentColorArgb == 0xFFC6FF3DL || accentColorArgb == 0xFFC8FF4DL ||
        accentColorArgb == 0xFF7CE7B2L || accentColorArgb == 0xFF7C9CFFL ||
        accentColorArgb == 0xFF3E8BFFL || accentColorArgb == 0xFF6750A4L

    val darkAccent = when {
        themePreset != ThemePreset.ELECTRIC_LIME && accentColorArgb == spec.darkPrimaryArgb -> Color(spec.darkPrimaryArgb)
        themePreset == ThemePreset.ELECTRIC_LIME && isLegacyDefault -> Color(spec.darkPrimaryArgb)
        else -> Color(accentColorArgb)
    }
    val lightAccent = when {
        themePreset == ThemePreset.ELECTRIC_LIME && isLegacyDefault -> Color(spec.lightPrimaryArgb)
        else -> resolveLightReadableAccent(accentColorArgb, spec)
    }

    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        darkTheme -> darkColorScheme(
            primary = darkAccent,
            onPrimary = contrastOn(darkAccent, darkFallback = spec.darkBg, lightFallback = spec.darkText),
            primaryContainer = darkAccent.copy(alpha = 0.16f),
            onPrimaryContainer = darkAccent,
            secondary = spec.darkSecondary,
            onSecondary = contrastOn(spec.darkSecondary, darkFallback = spec.darkBg, lightFallback = spec.darkText),
            secondaryContainer = darkAccent.copy(alpha = 0.18f),
            onSecondaryContainer = darkAccent,
            tertiary = spec.darkTertiary,
            onTertiary = contrastOn(spec.darkTertiary, darkFallback = spec.darkBg, lightFallback = spec.darkText),
            tertiaryContainer = spec.darkTrack,
            onTertiaryContainer = spec.darkText,
            background = spec.darkBg,
            onBackground = spec.darkText,
            surface = spec.darkCard,
            onSurface = spec.darkText,
            surfaceVariant = spec.darkTrack,
            onSurfaceVariant = spec.darkMuted,
            surfaceContainerLowest = spec.darkBg,
            surfaceContainerLow = spec.darkCard,
            surfaceContainer = spec.darkCard,
            surfaceContainerHigh = spec.darkTrack,
            surfaceContainerHighest = spec.darkTrack,
            outline = Color(0xFF5A618A),
            outlineVariant = spec.darkBorder,
            error = ElectricLocked,
            onError = spec.darkBg
        )
        else -> lightColorScheme(
            primary = lightAccent,
            onPrimary = contrastOn(lightAccent, darkFallback = spec.lightText, lightFallback = Color.White),
            primaryContainer = lightAccent.copy(alpha = 0.14f),
            onPrimaryContainer = lightAccent,
            secondary = spec.lightSecondary,
            onSecondary = contrastOn(spec.lightSecondary, darkFallback = spec.lightText, lightFallback = Color.White),
            secondaryContainer = lightAccent.copy(alpha = 0.14f),
            onSecondaryContainer = lightAccent,
            tertiary = spec.lightSecondary,
            onTertiary = contrastOn(spec.lightSecondary, darkFallback = spec.lightText, lightFallback = Color.White),
            background = spec.lightBg,
            onBackground = spec.lightText,
            surface = spec.lightCard,
            onSurface = spec.lightText,
            surfaceVariant = spec.lightTrack,
            onSurfaceVariant = spec.lightMuted,
            surfaceContainerLowest = spec.lightBg,
            surfaceContainerLow = spec.lightCard,
            surfaceContainer = spec.lightCard,
            surfaceContainerHigh = spec.lightTrack,
            surfaceContainerHighest = spec.lightTrack,
            outline = Color(0xFF8C90B0),
            outlineVariant = spec.lightBorder,
            error = Color(0xFFD93848),
            onError = Color.White
        )
    }

    val activeRingColors = buildList {
        add(if (darkTheme) darkAccent else lightAccent)
        spec.ringColors.drop(1).forEach { add(it) }
    }
    val appearance = LockOutAppearanceState(
        preset = themePreset,
        borderStyle = cardBorderStyle,
        cornerStyle = cardCornerStyle,
        ringPalette = activeRingColors,
        lockTop = spec.lockTop,
        lockMid = spec.lockMid,
        lockBottom = spec.lockViolet
    )

    CompositionLocalProvider(
        LocalLockOutAppearance provides appearance,
        LocalUse24HourClock provides use24HourClock
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = ElectricTypography,
            content = content
        )
    }
}
