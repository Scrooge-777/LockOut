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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.lockout.app.data.prefs.ThemeMode

val DarkBg = Color(0xFF0E0F13)
val DarkSurface = Color(0xFF191B22)
val DarkSurfaceAlt = Color(0xFF22252F)
val AccentBlue = Color(0xFF7C9CFF)
val SuccessGreen = Color(0xFF5DD39E)
val WarningAmber = Color(0xFFF6C453)
val DangerRed = Color(0xFFFF6B6B)

val LightBg = Color(0xFFF6F7FB)
val LightSurface = Color(0xFFFFFFFF)
val LightSurfaceAlt = Color(0xFFECEEF5)
val LightAccent = Color(0xFF4F6EF7)
val LightSuccess = Color(0xFF24A86F)

// Kept for existing screens until redesigned in next step
val OneUiBlue = AccentBlue
val OneUiTeal = SuccessGreen
val OneUiGreen = SuccessGreen
val OneUiGrey = Color(0xFF8E9299)

private val CalmTypography = Typography(
    headlineLarge = TextStyle(fontSize = 28.sp, lineHeight = 34.sp, fontWeight = FontWeight.SemiBold),
    headlineMedium = TextStyle(fontSize = 28.sp, lineHeight = 34.sp, fontWeight = FontWeight.SemiBold),
    titleLarge = TextStyle(fontSize = 22.sp, lineHeight = 28.sp, fontWeight = FontWeight.SemiBold),
    titleMedium = TextStyle(fontSize = 18.sp, lineHeight = 24.sp, fontWeight = FontWeight.Medium),
    titleSmall = TextStyle(fontSize = 16.sp, lineHeight = 22.sp, fontWeight = FontWeight.Medium),
    bodyLarge = TextStyle(fontSize = 16.sp, lineHeight = 24.sp),
    bodyMedium = TextStyle(fontSize = 16.sp, lineHeight = 22.sp),
    bodySmall = TextStyle(fontSize = 14.sp, lineHeight = 20.sp),
    labelLarge = TextStyle(fontSize = 16.sp, lineHeight = 20.sp, fontWeight = FontWeight.Medium),
    labelMedium = TextStyle(fontSize = 14.sp, lineHeight = 18.sp, fontWeight = FontWeight.Medium),
    labelSmall = TextStyle(fontSize = 14.sp, lineHeight = 18.sp)
)

@Composable
fun LockOutTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    dynamicColor: Boolean = false,
    accentColorArgb: Long = 0xFF7C9CFFL,
    content: @Composable () -> Unit
) {
    val context = LocalContext.current
    val darkTheme = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }

    val customAccent = Color(accentColorArgb)
    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        darkTheme -> darkColorScheme(
            primary = if (accentColorArgb == 0xFF3E8BFFL || accentColorArgb == 0xFF6750A4L) AccentBlue else customAccent,
            onPrimary = Color(0xFF0E0F13),
            primaryContainer = DarkSurfaceAlt,
            onPrimaryContainer = Color.White,
            secondary = SuccessGreen,
            onSecondary = Color(0xFF0E0F13),
            background = DarkBg,
            onBackground = Color(0xFFF2F4F8),
            surface = DarkBg,
            onSurface = Color(0xFFF2F4F8),
            surfaceVariant = DarkSurface,
            onSurfaceVariant = Color(0xFFA8AEBD),
            surfaceContainer = DarkSurface,
            surfaceContainerHigh = DarkSurfaceAlt,
            error = DangerRed,
            onError = Color(0xFF0E0F13)
        )
        else -> lightColorScheme(
            primary = if (accentColorArgb == 0xFF3E8BFFL || accentColorArgb == 0xFF6750A4L) LightAccent else customAccent,
            onPrimary = Color.White,
            primaryContainer = LightSurfaceAlt,
            onPrimaryContainer = Color(0xFF14161D),
            secondary = LightSuccess,
            onSecondary = Color.White,
            background = LightBg,
            onBackground = Color(0xFF14161D),
            surface = LightBg,
            onSurface = Color(0xFF14161D),
            surfaceVariant = LightSurface,
            onSurfaceVariant = Color(0xFF5A6072),
            surfaceContainer = LightSurface,
            surfaceContainerHigh = LightSurfaceAlt,
            error = Color(0xFFD9383A),
            onError = Color.White
        )
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = CalmTypography,
        content = content
    )
}
