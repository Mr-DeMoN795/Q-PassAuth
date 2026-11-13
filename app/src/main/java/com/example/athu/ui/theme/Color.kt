package com.example.athu.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb

// Android Material 3 Obsidian Cyber & Sunset Ember Palette
val M3ObsidianDark = Color(0xFF0F1017)
val M3SurfaceDark = Color(0xFF151620)
val M3SurfaceContainerLowest = Color(0xFF0B0C12)
val M3SurfaceContainerLow = Color(0xFF13141C)
val M3SurfaceContainer = Color(0xFF1B1C26)
val M3SurfaceContainerHigh = Color(0xFF222431)
val M3SurfaceContainerHighest = Color(0xFF2B2E3D)

val M3OutlineDark = Color(0xFF2C2F40)
val M3OutlineVariant = Color(0x2BFFFFFF)

// Cherry Red & Obsidian Cyber Palette (User requested Cherry Red)
val CherryRedPrimary = Color(0xFFE50914)
val CherryRedVibrant = Color(0xFFFF2A4D)
val CherryRedLight = Color(0xFFFF5277)
val CherryRedDark = Color(0xFFB81D24)
val CherryRedDeep = Color(0xFF8B0000)
val CherryGradientTop = Color(0xFFE50914)
val CherryGradientMid = Color(0xFFB81D24)
val CherryGradientDark = Color(0xFF14070A)

val EmberOrangeLight = CherryRedLight
val EmberOrangePrimary = CherryRedPrimary
val EmberCoral = CherryRedVibrant
val EmberCrimson = CherryRedDark
val SunsetGradientTop = CherryGradientTop
val SunsetGradientMid = CherryGradientMid
val SunsetGradientDark = CherryGradientDark

// AutoFill Banner (Cherry Red gradient)
val AutoFillBannerStart = Color(0xFFE50914)
val AutoFillBannerEnd = Color(0xFF8E0710)

// Dock and Frosted Cards
val FrostedPillBackground = Color(0xFF1B1C26)
val FrostedPillBorder = Color(0x22FFFFFF)
val FrostedBadgeContainer = Color(0x38FFFFFF)
val FrostedBadgeBorder = Color(0x4DFFFFFF)
val FloatingDockBackground = Color(0xF2161722)
val DockIconInactive = Color(0xFF8F94A6)
val TextSeeAll = Color.White

val M3PrimaryRuby = CherryRedPrimary
val M3OnPrimary = Color(0xFFFFFFFF)
val M3PrimaryContainer = Color(0xFF4A0006)
val M3OnPrimaryContainer = Color(0xFFFFDAD6)

val M3SecondaryRuby = CherryRedVibrant
val M3OnSecondary = Color(0xFFFFFFFF)
val M3SecondaryContainer = Color(0xFF2B161B)
val M3OnSecondaryContainer = Color(0xFFFFDAD9)

val M3TertiaryNeon = CherryRedLight
val M3OnTertiary = Color(0xFFFFFFFF)
val M3TertiaryContainer = Color(0xFF5D0017)
val M3OnTertiaryContainer = Color(0xFFFFD9DE)

val M3TextPrimary = Color(0xFFFFFFFF)
val M3TextSecondary = Color(0xFF9FA5B6)
val M3TextTertiary = Color(0xFF6E7488)

val M3CodeBlue = Color(0xFFFF8599)
val M3TimerWarning = Color(0xFFFFB300)
val M3TimerCritical = Color(0xFFFF334B)
val M3Success = Color(0xFF00E676)

/**
 * Dynamic Material 3 theme colors generated based on user-selected hue / primary color.
 */
data class AppThemeColors(
    val primary: Color,
    val vibrant: Color,
    val light: Color,
    val dark: Color,
    val deep: Color,
    val gradientTop: Color,
    val gradientMid: Color,
    val gradientDark: Color,
    val bannerStart: Color,
    val bannerEnd: Color,
    val hexCode: String
)

/**
 * Palette presets for quick segment selection.
 */
data class ColorSegmentPreset(
    val name: String,
    val color: Color
)

val ColorSegmentPresets = listOf(
    ColorSegmentPreset("Cherry Red", Color(0xFFE50914)),
    ColorSegmentPreset("Flame Orange", Color(0xFFFF6D00)),
    ColorSegmentPreset("Sunset Amber", Color(0xFFFFB300)),
    ColorSegmentPreset("Emerald Green", Color(0xFF00E676)),
    ColorSegmentPreset("Cyber Cyan", Color(0xFF00E5FF)),
    ColorSegmentPreset("Electric Blue", Color(0xFF2979FF)),
    ColorSegmentPreset("Neon Purple", Color(0xFF9D4EDD)),
    ColorSegmentPreset("Hot Magenta", Color(0xFFFF1493)),
    ColorSegmentPreset("Rose Pink", Color(0xFFFF4081))
)

fun computeAppThemeColors(baseColor: Color): AppThemeColors {
    val hsv = FloatArray(3)
    val argb = baseColor.toArgb()
    android.graphics.Color.colorToHSV(argb, hsv)
    val hue = hsv[0]
    val sat = hsv[1].coerceIn(0.55f, 1f)
    val value = hsv[2].coerceIn(0.75f, 1f)

    val vibrantArgb = android.graphics.Color.HSVToColor(floatArrayOf(hue, 1f, 1f))
    val lightArgb = android.graphics.Color.HSVToColor(floatArrayOf(hue, (sat * 0.45f).coerceAtLeast(0.35f), 1f))
    val darkArgb = android.graphics.Color.HSVToColor(floatArrayOf(hue, sat, 0.55f))
    val deepArgb = android.graphics.Color.HSVToColor(floatArrayOf(hue, 1f, 0.10f))

    val hex = String.format("#%06X", (0xFFFFFF and argb))

    return AppThemeColors(
        primary = baseColor,
        vibrant = Color(vibrantArgb),
        light = Color(lightArgb),
        dark = Color(darkArgb),
        deep = Color(deepArgb),
        gradientTop = baseColor,
        gradientMid = Color(darkArgb),
        gradientDark = Color(deepArgb),
        bannerStart = baseColor,
        bannerEnd = Color(darkArgb),
        hexCode = hex
    )
}