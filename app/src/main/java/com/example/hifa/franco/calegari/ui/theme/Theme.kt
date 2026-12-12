package com.example.hifa.franco.calegari.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat

private val DarkColorScheme = darkColorScheme(
    primary = HifaBrandDark,
    onPrimary = Color(0xFF28000F),
    primaryContainer = Color(0xFF5D1330),
    onPrimaryContainer = Color(0xFFFFD9E2),
    secondary = HifaLogoTeal,
    onSecondary = Color(0xFF00201C),
    secondaryContainer = Color(0xFF004F47),
    onSecondaryContainer = Color(0xFF9AF6E9),
    tertiary = HifaLogoBlue,
    onTertiary = Color.White,
    background = HifaBgDark,
    onBackground = HifaTextDark,
    surface = HifaSurfaceDark,
    onSurface = HifaTextDark,
    surfaceVariant = HifaSurfaceAltDark,
    onSurfaceVariant = HifaMutedDark,
    outline = HifaOutlineDark,
    error = HifaDanger,
    onError = Color.White
)

private val LightColorScheme = lightColorScheme(
    primary = HifaBrandLight,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFFFD9E2),
    onPrimaryContainer = Color(0xFF3E0018),
    secondary = HifaLogoTeal,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFCFF8F2),
    onSecondaryContainer = Color(0xFF00201C),
    tertiary = HifaLogoBlue,
    onTertiary = Color.White,
    background = HifaBgLight,
    onBackground = HifaTextLight,
    surface = HifaSurfaceLight,
    onSurface = HifaTextLight,
    surfaceVariant = HifaSurfaceAltLight,
    onSurfaceVariant = HifaMutedLight,
    outline = HifaOutlineLight,
    error = HifaDanger,
    onError = Color.White
)

@Composable
fun HifaTheme(
    themePreference: String = "system",
    content: @Composable () -> Unit
) {
    val systemDark = isSystemInDarkTheme()
    val darkTheme = when (themePreference.lowercase()) {
        "dark" -> true
        "light" -> false
        else -> systemDark
    }

    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            WindowCompat.getInsetsController(window, view).isAppearanceLightStatusBars = !darkTheme
            WindowCompat.getInsetsController(window, view).isAppearanceLightNavigationBars = !darkTheme
        }
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        content = content
    )
}
