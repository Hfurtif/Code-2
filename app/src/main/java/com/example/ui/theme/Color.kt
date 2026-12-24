package com.example.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import kotlin.math.abs

// Palette Émeraude Sombre (par défaut)
val NuitBackground = Color(0xFF07110F)
val NuitSurface = Color(0xFF0F1C19)
val NuitSurfaceElevated = Color(0xFF162823)
val NuitBorder = Color(0xFF1E352F)
val NuitTextPrimary = Color(0xFFEAF5F0)
val NuitTextSecondary = Color(0xFF8CA69D)
val NuitBottomBar = Color(0xFF0F1C19)
val NuitAccent = Color(0xFF54E0A4)
val NuitSphereDot = Color(0xFF54E0A4)
val NuitSphereGold = Color(0xFF8CA69D)

// Palette Émeraude Clair
val LinBackground = Color(0xFFF4F8F6)
val LinSurface = Color(0xFFFFFFFF)
val LinSurfaceElevated = Color(0xFFE9F2EE)
val LinBorder = Color(0xFFD5E3DD)
val LinTextPrimary = Color(0xFF0C1F19)
val LinTextSecondary = Color(0xFF4F6B62)
val LinBottomBar = Color(0xFFFFFFFF)
val LinAccent = Color(0xFF0E8F62)
val LinSphereDot = Color(0xFF0E8F62)
val LinSphereGold = Color(0xFF4F6B62)

// Sémantiques Émeraude
val AlertCoral = Color(0xFFFF7A66)
val StatusSuccess = Color(0xFF54E0A4)
val StatusSuccessLight = Color(0xFF0E8F62)
val StatusWarning = Color(0xFFFFB866)
val StatusError = AlertCoral

data class AccentPreset(
    val id: String,
    val label: String,
    val color: Color,
    val hue: Float,
    val saturation: Float,
    val lightness: Float
)

val AccentPresets = listOf(
    AccentPreset("emeraude", "Émeraude", Color(0xFF54E0A4), 154f, 0.69f, 0.60f),
    AccentPreset("corail", "Corail", Color(0xFFFF7A66), 8f, 1.0f, 0.70f),
    AccentPreset("lagon", "Lagon", Color(0xFF45D1C8), 176f, 0.60f, 0.55f),
    AccentPreset("ambre", "Ambre", Color(0xFFFFB866), 32f, 1.0f, 0.70f),
    AccentPreset("ciel", "Ciel", Color(0xFF64B8E6), 201f, 0.73f, 0.65f),
    AccentPreset("sauge", "Sauge", Color(0xFF7AD69E), 143f, 0.53f, 0.66f),
    AccentPreset("brume", "Brume", Color(0xFF8CA69D), 159f, 0.14f, 0.60f),
    AccentPreset("cobalt", "Cobalt", Color(0xFF5A98E6), 213f, 0.73f, 0.63f)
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
    return if (background.luminance() > 0.45f) Color(0xFF07110F) else Color(0xFFF4F8F6)
}

/** Les 6 nuances d'intensité pour une teinte et saturation données. */
fun intensitySwatches(hue: Float, saturation: Float): List<Color> {
    val lightnessSteps = listOf(0.32f, 0.42f, 0.54f, 0.67f, 0.78f, 0.88f)
    return lightnessSteps.map { l -> hslToColor(hue, saturation, l) }
}
