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
import kotlin.math.abs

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
    val alertCoral: Color,
    val success: Color,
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
        accent = NuitAccent,
        onAccent = Color(0xFF07110F),
        alertCoral = AlertCoral,
        success = StatusSuccess,
        bottomBarBackground = NuitBottomBar,
        sphereDotPrimary = NuitSphereDot,
        sphereDotGold = NuitSphereGold
    )
}

val CodeShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(14.dp),
    extraLarge = RoundedCornerShape(14.dp)
)

object CodeTheme {
    val colors: CodeColors
        @Composable
        get() = LocalCodeColors.current
}

@Composable
fun CodeAppTheme(
    themeMode: ThemeMode = ThemeMode.NUIT,
    accentHue: Float = 154f,
    accentSaturation: Float = 0.69f,
    accentLightness: Float = 0.60f,
    content: @Composable () -> Unit
) {
    val isDark = when (themeMode) {
        ThemeMode.NUIT -> true
        ThemeMode.LIN -> false
        ThemeMode.AUTO -> isSystemInDarkTheme()
    }

    // L'ancien préréglage par défaut (pervenche 235°) et le nouveau (émeraude 154°)
    // basculent automatiquement sur les couleurs exactes de l'identité Émeraude.
    val isDefaultAccent = (abs(accentHue - 235f) < 1f && abs(accentSaturation - 0.35f) < 0.02f) ||
        (abs(accentHue - 154f) < 1f && abs(accentSaturation - 0.69f) < 0.02f && abs(accentLightness - 0.60f) < 0.02f)

    val effectiveAccent = if (isDefaultAccent) {
        if (isDark) NuitAccent else LinAccent
    } else {
        val raw = hslToColor(accentHue, accentSaturation, accentLightness)
        if (!isDark && accentLightness > 0.58f) {
            hslToColor(accentHue, accentSaturation.coerceAtLeast(0.45f), 0.34f)
        } else {
            raw
        }
    }
    val onAccent = contrastTextFor(effectiveAccent)
    val successColor = if (isDark) StatusSuccess else StatusSuccessLight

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
            alertCoral = AlertCoral,
            success = successColor,
            bottomBarBackground = NuitBottomBar,
            sphereDotPrimary = effectiveAccent,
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
            alertCoral = AlertCoral,
            success = successColor,
            bottomBarBackground = LinBottomBar,
            sphereDotPrimary = effectiveAccent,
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
            error = AlertCoral,
            onError = Color(0xFF07110F)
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
            error = Color(0xFFC94433),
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
