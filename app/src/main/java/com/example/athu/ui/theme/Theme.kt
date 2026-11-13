package com.example.athu.ui.theme

import android.app.Activity
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat

// Official Material 3 Shape Scale
val M3Shapes = Shapes(
    extraSmall = RoundedCornerShape(4.dp),
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(18.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

private val M3CyberDarkColorScheme = darkColorScheme(
    primary = M3PrimaryRuby,
    onPrimary = M3OnPrimary,
    primaryContainer = M3PrimaryContainer,
    onPrimaryContainer = M3OnPrimaryContainer,
    secondary = M3SecondaryRuby,
    onSecondary = M3OnSecondary,
    secondaryContainer = M3SecondaryContainer,
    onSecondaryContainer = M3OnSecondaryContainer,
    tertiary = M3TertiaryNeon,
    onTertiary = M3OnTertiary,
    tertiaryContainer = M3TertiaryContainer,
    onTertiaryContainer = M3OnTertiaryContainer,
    background = M3ObsidianDark,
    onBackground = M3TextPrimary,
    surface = M3SurfaceDark,
    onSurface = M3TextPrimary,
    surfaceVariant = M3SurfaceContainer,
    onSurfaceVariant = M3TextSecondary,
    surfaceContainerLowest = M3SurfaceContainerLowest,
    surfaceContainerLow = M3SurfaceContainerLow,
    surfaceContainer = M3SurfaceContainer,
    surfaceContainerHigh = M3SurfaceContainerHigh,
    surfaceContainerHighest = M3SurfaceContainerHighest,
    outline = M3OutlineDark,
    outlineVariant = M3OutlineVariant,
    error = M3TimerCritical,
    onError = Color.White,
    errorContainer = Color(0xFF60000A),
    onErrorContainer = Color(0xFFFFDAD6)
)

val LocalAppThemeColors = androidx.compose.runtime.staticCompositionLocalOf {
    computeAppThemeColors(CherryRedPrimary)
}

@Composable
fun AthuTheme(
    primaryColor: Color = CherryRedPrimary,
    content: @Composable () -> Unit
) {
    val themeColors = androidx.compose.runtime.remember(primaryColor) {
        computeAppThemeColors(primaryColor)
    }

    val dynamicColorScheme = androidx.compose.runtime.remember(themeColors) {
        M3CyberDarkColorScheme.copy(
            primary = themeColors.primary,
            secondary = themeColors.vibrant,
            tertiary = themeColors.light,
            primaryContainer = themeColors.deep,
            onPrimary = Color.White
        )
    }

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window
            if (window != null) {
                window.statusBarColor = Color.Transparent.toArgb()
                window.navigationBarColor = Color.Transparent.toArgb()
                val insetsController = WindowCompat.getInsetsController(window, view)
                insetsController.isAppearanceLightStatusBars = false
                insetsController.isAppearanceLightNavigationBars = false
            }
        }
    }

    androidx.compose.runtime.CompositionLocalProvider(
        LocalAppThemeColors provides themeColors
    ) {
        MaterialTheme(
            colorScheme = dynamicColorScheme,
            typography = Typography,
            shapes = M3Shapes,
            content = content
        )
    }
}