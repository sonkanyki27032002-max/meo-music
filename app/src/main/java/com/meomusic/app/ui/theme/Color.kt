package com.meomusic.app.ui.theme

import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color

// ==========================================
// 1. Signature Edition (Sony Walkman WM1ZM2 Luxury Style)
// ==========================================
val SignatureBlack = Color(0xFF0A0A0C)
val SignatureSurface = Color(0xFF141418)
val SignatureSurfaceElevated = Color(0xFF1E1E24)
val SignatureBorder = Color(0xFF33333E)
val SignatureGold = Color(0xFFE5B869)
val GoldChampagne = Color(0xFFE5B869)
val OledBlack = Color(0xFF000000)
val SignatureGoldLight = Color(0xFFF3D089)
val SignatureGoldDark = Color(0xFFC59A45)
val SignatureGoldGlow = Color(0x33E5B869)
val SignatureTextPrimary = Color(0xFFFFFFFF)
val SignatureTextSecondary = Color(0xFFA6A6B3)

// ==========================================
// 2. Purple Dream Theme (Default Sony Xperia Style)
// ==========================================
val XperiaBlack = Color(0xFF0A0A0A)
val XperiaSurface = Color(0xFF141318)
val XperiaSurfaceElevated = Color(0xFF1D1B26)
val XperiaSurfaceGlass = Color(0x33252038)
val XperiaBorder = Color(0xFF2B273C)

val XperiaPurple = Color(0xFF6F4FF2)
val XperiaPurpleLight = Color(0xFFB89CFF)
val XperiaPurpleGlow = Color(0xFF5333D6)
val XperiaPurpleSubtle = Color(0x266F4FF2)

val XperiaTextPrimary = Color(0xFFFFFFFF)
val XperiaTextSecondary = Color(0xFFA0A0A0)
val XperiaTextMuted = Color(0xFF656372)

// ==========================================
// 3. Sonic Minimal Theme (Audiophile Stark Black & Silver)
// ==========================================
val SonicBlack = Color(0xFF08080A)
val SonicSurface = Color(0xFF121316)
val SonicSurfaceElevated = Color(0xFF1C1D22)
val SonicBorder = Color(0xFF2B2D36)
val SonicSilver = Color(0xFFE2E8F0)
val SonicSilverMuted = Color(0xFF94A3B8)
val SonicAccent = Color(0xFFFFFFFF)

// ==========================================
// 4. Retro Player Theme (Vintage Hi-Fi Olive, Amber & Lime)
// ==========================================
val RetroDarkChassis = Color(0xFF0D110D)
val RetroSurface = Color(0xFF161B15)
val RetroSurfaceElevated = Color(0xFF20261E)
val RetroBorder = Color(0xFF2E382A)
val RetroAmber = Color(0xFFF59E0B)
val RetroLime = Color(0xFF84CC16)
val RetroTextPrimary = Color(0xFFF0FDF4)
val RetroTextSecondary = Color(0xFFA3B39C)

// Audiophile Gold Badge
val XperiaGoldHiRes = Color(0xFFDFB15B)
val XperiaGoldHiResGlow = Color(0x33DFB15B)

// Gradients
val SignatureGoldGradient = Brush.verticalGradient(
    colors = listOf(
        SignatureGoldLight,
        SignatureGoldDark
    )
)

val XperiaPurpleGradient = Brush.verticalGradient(
    colors = listOf(
        Color(0xFF886BFF),
        Color(0xFF6F4FF2)
    )
)

val XperiaCardGradient = Brush.verticalGradient(
    colors = listOf(
        Color(0xFF1F1B2C),
        Color(0xFF131218)
    )
)
