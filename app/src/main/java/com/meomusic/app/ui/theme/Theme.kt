package com.meomusic.app.ui.theme

import android.app.Activity
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import com.meomusic.app.playback.AppThemeMode

private val SignatureColorScheme = darkColorScheme(
    primary = SignatureGold,
    onPrimary = SignatureBlack,
    primaryContainer = SignatureSurfaceElevated,
    onPrimaryContainer = SignatureGoldLight,
    secondary = SignatureGoldLight,
    onSecondary = SignatureBlack,
    background = SignatureBlack,
    onBackground = SignatureTextPrimary,
    surface = SignatureSurface,
    onSurface = SignatureTextPrimary,
    surfaceVariant = SignatureSurfaceElevated,
    onSurfaceVariant = SignatureTextSecondary,
    outline = SignatureBorder
)

private val PurpleDreamColorScheme = darkColorScheme(
    primary = XperiaPurple,
    onPrimary = XperiaTextPrimary,
    primaryContainer = XperiaPurpleSubtle,
    onPrimaryContainer = XperiaPurpleLight,
    secondary = XperiaPurpleLight,
    onSecondary = XperiaBlack,
    background = XperiaBlack,
    onBackground = XperiaTextPrimary,
    surface = XperiaSurface,
    onSurface = XperiaTextPrimary,
    surfaceVariant = XperiaSurfaceElevated,
    onSurfaceVariant = XperiaTextSecondary,
    outline = XperiaBorder
)

private val SonicMinimalColorScheme = darkColorScheme(
    primary = SonicSilver,
    onPrimary = SonicBlack,
    primaryContainer = SonicSurfaceElevated,
    onPrimaryContainer = SonicSilver,
    secondary = SonicSilverMuted,
    onSecondary = SonicBlack,
    background = SonicBlack,
    onBackground = SonicSilver,
    surface = SonicSurface,
    onSurface = SonicSilver,
    surfaceVariant = SonicSurfaceElevated,
    onSurfaceVariant = SonicSilverMuted,
    outline = SonicBorder
)

private val RetroPlayerColorScheme = darkColorScheme(
    primary = RetroAmber,
    onPrimary = RetroDarkChassis,
    primaryContainer = RetroSurfaceElevated,
    onPrimaryContainer = RetroAmber,
    secondary = RetroLime,
    onSecondary = RetroDarkChassis,
    background = RetroDarkChassis,
    onBackground = RetroTextPrimary,
    surface = RetroSurface,
    onSurface = RetroTextPrimary,
    surfaceVariant = RetroSurfaceElevated,
    onSurfaceVariant = RetroTextSecondary,
    outline = RetroBorder
)

@Composable
fun MeoMusicTheme(
    themeMode: AppThemeMode = AppThemeMode.SIGNATURE_WM1ZM2,
    content: @Composable () -> Unit
) {
    val view = LocalView.current
    val colorScheme = when (themeMode) {
        AppThemeMode.SIGNATURE_WM1ZM2 -> SignatureColorScheme
        AppThemeMode.PURPLE_DREAM -> PurpleDreamColorScheme
        AppThemeMode.SONIC_MINIMAL -> SonicMinimalColorScheme
        AppThemeMode.RETRO_PLAYER -> RetroPlayerColorScheme
    }

    val statusBarColor = colorScheme.background

    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as Activity).window
            window.statusBarColor = statusBarColor.toArgb()
            window.navigationBarColor = statusBarColor.toArgb()
            val windowInsetsController = WindowCompat.getInsetsController(window, view)
            windowInsetsController.isAppearanceLightStatusBars = false
            windowInsetsController.isAppearanceLightNavigationBars = false
        }
    }

    MaterialTheme(
        colorScheme = colorScheme,
        shapes = XperiaShapes,
        typography = XperiaTypography,
        content = content
    )
}
