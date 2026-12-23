package com.example.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import kotlin.math.abs

// Palette Nuit (sombre par défaut)
val NuitBackground = Color(0xFF0E0C11)
val NuitSurface = Color(0xFF16151B)
val NuitSurfaceElevated = Color(0xFF1D1B24)
val NuitBorder = Color(0xFF26252E)
val NuitTextPrimary = Color(0xFFF2EFE8)
val NuitTextSecondary = Color(0xFF8A8890)
val NuitBottomBar = Color(0xFF0E0C11)
val NuitSphereDot = Color(0xFFB7BDD8)
val NuitSphereGold = Color(0xFFE5C668)

// Palette Lin (clair parchemin)
val LinBackground = Color(0xFFFAF7F0)
val LinSurface = Color(0xFFF2ECE0)
val LinSurfaceElevated = Color(0xFFECE4D4)
val LinBorder = Color(0xFFDDD4C2)
val LinTextPrimary = Color(0xFF2A2118)
val LinTextSecondary = Color(0xFF6B5F52)
val LinBottomBar = Color(0xFFF6F1E6)
val LinSphereDot = Color(0xFF565E7E)
val LinSphereGold = Color(0xFFC2952C)

// Sémantiques
val StatusSuccess = Color(0xFF6CC17D)
val StatusWarning = Color(0xFFE5B84B)
val StatusError = Color(0xFFE07373)

data class AccentPreset(
    val id: String,
    val label: String,
    val color: Color,
    val hue: Float,
    val saturation: Float,
    val lightness: Float
)

val AccentPresets = listOf(
    AccentPreset("pervenche", "Pervenche", Color(0xFF8E93C9), 235f, 0.35f, 0.67f),
    AccentPreset("ivoire", "Ivoire", Color(0xFFEAE3CE), 45f, 0.41f, 0.86f),
    AccentPreset("ambre", "Ambre", Color(0xFFE5B84B), 42f, 0.75f, 0.60f),
    AccentPreset("sauge", "Sauge", Color(0xFF6CC17D), 132f, 0.41f, 0.59f),
    AccentPreset("ciel", "Ciel", Color(0xFF64B0E6), 205f, 0.73f, 0.65f),
    AccentPreset("corail", "Corail", Color(0xFFDF7A82), 355f, 0.61f, 0.68f),
    AccentPreset("cobalt", "Cobalt", Color(0xFF4A82DF), 217f, 0.70f, 0.58f),
    AccentPreset("ardoise", "Ardoise", Color(0xFF8F8F96), 240f, 0.03f, 0.57f)
)

/** Convertit HSL (H: 0..360, S: 0..1, L: 0..1) en Color Compose. */
fun hslToColor(hue: Float, saturation: Float, lightness: Float): Color {
    val h = ((hue % 360f) + 360f) % 360f
    val s = saturation.coerceIn(0f, 1f)
    val l = lightness.coerceIn(0f, 1f)
    val c = (1f - abs(2f * l - 1f)) * s
    val x = c * (1f - abs((h / 60f) % 2f - 1f))
    val m = l - c / 2f
    val (r, g, b) = when {
        h < 60f -> Triple(c, x, 0f)
        h < 120f -> Triple(x, c, 0f)
        h < 180f -> Triple(0f, c, x)
        h < 240f -> Triple(0f, x, c)
        h < 300f -> Triple(x, 0f, c)
        else -> Triple(c, 0f, x)
    }
    return Color(
        red = (r + m).coerceIn(0f, 1f),
        green = (g + m).coerceIn(0f, 1f),
        blue = (b + m).coerceIn(0f, 1f),
        alpha = 1f
    )
}

/** Retourne automatiquement un texte sombre ou clair pour un contraste optimal sur la couleur d'accent. */
fun contrastTextFor(background: Color): Color {
    return if (background.luminance() > 0.48f) Color(0xFF141318) else Color(0xFFFAF8F4)
}

/** Les 6 nuances d'intensité pour une teinte et saturation données. */
fun intensitySwatches(hue: Float, saturation: Float): List<Color> {
    val lightnessSteps = listOf(0.32f, 0.42f, 0.54f, 0.67f, 0.78f, 0.88f)
    return lightnessSteps.map { l -> hslToColor(hue, saturation, l) }
}
