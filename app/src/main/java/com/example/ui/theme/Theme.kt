package com.example.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat

enum class ThemeMode(val id: String) {
    NUIT("nuit"),
    LIN("lin"),
    AUTO("auto");

    companion object {
        fun fromId(id: String): ThemeMode = entries.firstOrNull { it.id == id } ?: NUIT
    }
}

@Immutable
data class CodeColors(
    val isDark: Boolean,
    val background: Color,
    val surface: Color,
    val surfaceElevated: Color,
    val border: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val accent: Color,
    val onAccent: Color,
    val bottomBarBackground: Color,
    val sphereDotPrimary: Color,
    val sphereDotGold: Color
)

val LocalCodeColors = staticCompositionLocalOf {
    CodeColors(
        isDark = true,
        background = NuitBackground,
        surface = NuitSurface,
        surfaceElevated = NuitSurfaceElevated,
        border = NuitBorder,
        textPrimary = NuitTextPrimary,
        textSecondary = NuitTextSecondary,
        accent = Color(0xFF8E93C9),
        onAccent = Color(0xFF141318),
        bottomBarBackground = NuitBottomBar,
        sphereDotPrimary = NuitSphereDot,
        sphereDotGold = NuitSphereGold
    )
}

val CodeShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

object CodeTheme {
    val colors: CodeColors
        @Composable
        get() = LocalCodeColors.current
}

@Composable
fun CodeAppTheme(
    themeMode: ThemeMode = ThemeMode.NUIT,
    accentHue: Float = 235f,
    accentSaturation: Float = 0.35f,
    accentLightness: Float = 0.67f,
    content: @Composable () -> Unit
) {
    val isDark = when (themeMode) {
        ThemeMode.NUIT -> true
        ThemeMode.LIN -> false
        ThemeMode.AUTO -> isSystemInDarkTheme()
    }

    val rawAccent = hslToColor(accentHue, accentSaturation, accentLightness)
    val effectiveAccent = if (!isDark && accentLightness > 0.72f) {
        hslToColor(accentHue, accentSaturation.coerceAtLeast(0.28f), 0.45f)
    } else {
        rawAccent
    }
    val onAccent = contrastTextFor(effectiveAccent)

    val codeColors = if (isDark) {
        CodeColors(
            isDark = true,
            background = NuitBackground,
            surface = NuitSurface,
            surfaceElevated = NuitSurfaceElevated,
            border = NuitBorder,
            textPrimary = NuitTextPrimary,
            textSecondary = NuitTextSecondary,
            accent = effectiveAccent,
            onAccent = onAccent,
            bottomBarBackground = NuitBottomBar,
            sphereDotPrimary = NuitSphereDot,
            sphereDotGold = NuitSphereGold
        )
    } else {
        CodeColors(
            isDark = false,
            background = LinBackground,
            surface = LinSurface,
            surfaceElevated = LinSurfaceElevated,
            border = LinBorder,
            textPrimary = LinTextPrimary,
            textSecondary = LinTextSecondary,
            accent = effectiveAccent,
            onAccent = onAccent,
            bottomBarBackground = LinBottomBar,
            sphereDotPrimary = LinSphereDot,
            sphereDotGold = LinSphereGold
        )
    }

    val materialScheme = if (isDark) {
        darkColorScheme(
            primary = effectiveAccent,
            onPrimary = onAccent,
            secondary = effectiveAccent,
            onSecondary = onAccent,
            background = NuitBackground,
            onBackground = NuitTextPrimary,
            surface = NuitSurface,
            onSurface = NuitTextPrimary,
            surfaceVariant = NuitSurfaceElevated,
            onSurfaceVariant = NuitTextSecondary,
            outline = NuitBorder,
            error = StatusError,
            onError = Color(0xFF141318)
        )
    } else {
        lightColorScheme(
            primary = effectiveAccent,
            onPrimary = onAccent,
            secondary = effectiveAccent,
            onSecondary = onAccent,
            background = LinBackground,
            onBackground = LinTextPrimary,
            surface = LinSurface,
            onSurface = LinTextPrimary,
            surfaceVariant = LinSurfaceElevated,
            onSurfaceVariant = LinTextSecondary,
            outline = LinBorder,
            error = Color(0xFFB33A3A),
            onError = Color.White
        )
    }

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            val insetsController = WindowCompat.getInsetsController(window, view)
            insetsController.isAppearanceLightStatusBars = !isDark
            insetsController.isAppearanceLightNavigationBars = !isDark
        }
    }

    CompositionLocalProvider(LocalCodeColors provides codeColors) {
        MaterialTheme(
            colorScheme = materialScheme,
            typography = CodeTypography,
            shapes = CodeShapes,
            content = content
        )
    }
}
