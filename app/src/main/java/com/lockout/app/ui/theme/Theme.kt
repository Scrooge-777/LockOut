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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.lockout.app.R
import com.lockout.app.data.prefs.ThemeMode

// LockOut v2.0 Palette (exact match to approved design sheet)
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

// Matching Light Palette
val ElectricLightBg = Color(0xFFF4F5FF)
val ElectricLightCard = Color(0xFFFFFFFF)
val ElectricLightBorder = Color(0xFFDCDFF2)
val ElectricLightTrack = Color(0xFFE6E8F7)
val ElectricLightText = Color(0xFF101223)
val ElectricLightMuted = Color(0xFF5D6182)
val ElectricLightAccent = Color(0xFF4B3BD1)

// Aliases for existing references across screens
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

@Composable
fun LockOutTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    dynamicColor: Boolean = false,
    accentColorArgb: Long = 0xFFC6FF3DL,
    content: @Composable () -> Unit
) {
    val context = LocalContext.current
    val darkTheme = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }

    val isDefaultAccent = accentColorArgb == 0xFFC6FF3DL || accentColorArgb == 0xFFC8FF4DL ||
        accentColorArgb == 0xFF7CE7B2L || accentColorArgb == 0xFF7C9CFFL ||
        accentColorArgb == 0xFF3E8BFFL || accentColorArgb == 0xFF6750A4L

    val darkAccent = if (isDefaultAccent) ElectricLime else Color(accentColorArgb)
    val lightAccent = if (isDefaultAccent) ElectricLightAccent else Color(accentColorArgb)

    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        darkTheme -> darkColorScheme(
            primary = darkAccent,
            onPrimary = ElectricBg,
            primaryContainer = darkAccent.copy(alpha = 0.16f),
            onPrimaryContainer = darkAccent,
            secondary = ElectricViolet,
            onSecondary = ElectricText,
            secondaryContainer = darkAccent.copy(alpha = 0.18f),
            onSecondaryContainer = darkAccent,
            tertiary = ElectricCyan,
            onTertiary = ElectricBg,
            tertiaryContainer = ElectricTrack,
            onTertiaryContainer = ElectricText,
            background = ElectricBg,
            onBackground = ElectricText,
            surface = ElectricCard,
            onSurface = ElectricText,
            surfaceVariant = ElectricTrack,
            onSurfaceVariant = ElectricMuted,
            surfaceContainerLowest = ElectricBg,
            surfaceContainerLow = ElectricCard,
            surfaceContainer = ElectricCard,
            surfaceContainerHigh = ElectricTrack,
            surfaceContainerHighest = ElectricTrack,
            outline = Color(0xFF5A618A),
            outlineVariant = ElectricBorder,
            error = ElectricLocked,
            onError = ElectricBg
        )
        else -> lightColorScheme(
            primary = lightAccent,
            onPrimary = Color.White,
            primaryContainer = lightAccent.copy(alpha = 0.14f),
            onPrimaryContainer = lightAccent,
            secondary = ElectricViolet,
            onSecondary = Color.White,
            secondaryContainer = lightAccent.copy(alpha = 0.14f),
            onSecondaryContainer = lightAccent,
            tertiary = ElectricCyan,
            onTertiary = ElectricLightText,
            background = ElectricLightBg,
            onBackground = ElectricLightText,
            surface = ElectricLightCard,
            onSurface = ElectricLightText,
            surfaceVariant = ElectricLightTrack,
            onSurfaceVariant = ElectricLightMuted,
            surfaceContainerLowest = ElectricLightBg,
            surfaceContainerLow = ElectricLightCard,
            surfaceContainer = ElectricLightCard,
            surfaceContainerHigh = ElectricLightTrack,
            surfaceContainerHighest = ElectricLightTrack,
            outline = ElectricLightBorder,
            outlineVariant = ElectricLightBorder,
            error = Color(0xFFD93848),
            onError = Color.White
        )
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = ElectricTypography,
        content = content
    )
}
