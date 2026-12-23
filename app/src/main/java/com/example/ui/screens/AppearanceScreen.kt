package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.example.data.local.UserPreferences
import com.example.ui.components.CodeCard
import com.example.ui.components.CodeSubTopBar
import com.example.ui.components.MiniParticleSphere
import com.example.ui.theme.AccentPresets
import com.example.ui.theme.CodeTheme
import com.example.ui.theme.LinBackground
import com.example.ui.theme.LinSurface
import com.example.ui.theme.NuitBackground
import com.example.ui.theme.NuitSurface
import com.example.ui.theme.ThemeMode
import com.example.ui.theme.hslToColor
import com.example.ui.theme.intensitySwatches
import kotlin.math.abs

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AppearanceScreen(
    preferences: UserPreferences,
    onSelectTheme: (ThemeMode) -> Unit,
    onSelectPreset: (String) -> Unit,
    onHueChange: (Float) -> Unit,
    onLightnessChange: (Float) -> Unit,
    onReset: () -> Unit,
    onBack: () -> Unit
) {
    val colors = CodeTheme.colors
    val swatches = remember(preferences.accentHue, preferences.accentSaturation) {
        intensitySwatches(preferences.accentHue, preferences.accentSaturation)
    }
    val hueColors = remember {
        listOf(
            Color(0xFFE07A7A),
            Color(0xFFE8BE68),
            Color(0xFF72D078),
            Color(0xFF5DC4D8),
            Color(0xFF6B85E8),
            Color(0xFFC875E8),
            Color(0xFFE0708F)
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
            .navigationBarsPadding()
    ) {
        CodeSubTopBar(title = "Apparence", onBack = onBack)

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 580.dp)
                .align(Alignment.CenterHorizontally)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 10.dp)
        ) {
            Text(
                text = "Thème",
                style = MaterialTheme.typography.titleMedium,
                color = colors.textPrimary,
                modifier = Modifier.padding(bottom = 12.dp)
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                ThemePreviewCard(
                    title = "Nuit",
                    subtitle = "Sombre, presque noir et calme.",
                    mode = ThemeMode.NUIT,
                    selected = preferences.themeMode == ThemeMode.NUIT,
                    accent = colors.accent,
                    onClick = { onSelectTheme(ThemeMode.NUIT) },
                    modifier = Modifier.weight(1f)
                )
                ThemePreviewCard(
                    title = "Lin",
                    subtitle = "Clair, parchemin et argile.",
                    mode = ThemeMode.LIN,
                    selected = preferences.themeMode == ThemeMode.LIN,
                    accent = colors.accent,
                    onClick = { onSelectTheme(ThemeMode.LIN) },
                    modifier = Modifier.weight(1f)
                )
                ThemePreviewCard(
                    title = "Automatique",
                    subtitle = "Suit votre téléphone.",
                    mode = ThemeMode.AUTO,
                    selected = preferences.themeMode == ThemeMode.AUTO,
                    accent = colors.accent,
                    onClick = { onSelectTheme(ThemeMode.AUTO) },
                    modifier = Modifier.weight(1f)
                )
            }

            Spacer(modifier = Modifier.height(18.dp))

            // Carte d'aperçu en direct
            CodeCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    MiniParticleSphere(
                        accentColor = colors.accent,
                        modifier = Modifier.size(92.dp)
                    )
                    Spacer(modifier = Modifier.width(16.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Button(
                            onClick = {},
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = colors.accent,
                                contentColor = colors.onAccent
                            ),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Enregistrer")
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = "Un lien ressemble à ceci",
                            style = MaterialTheme.typography.titleSmall,
                            color = colors.accent
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Le texte sur votre couleur d'accent est choisi automatiquement pour le contraste.",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textSecondary
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(22.dp))

            Text(
                text = "Préréglages",
                style = MaterialTheme.typography.titleMedium,
                color = colors.textPrimary,
                modifier = Modifier.padding(bottom = 12.dp)
            )

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                AccentPresets.forEach { preset ->
                    val selected = preferences.accentPresetId == preset.id
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .clickable(role = Role.RadioButton) { onSelectPreset(preset.id) }
                            .testTag("accent_preset_${preset.id}"),
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(preset.color)
                                .then(
                                    if (selected) Modifier.border(2.5.dp, colors.textPrimary, CircleShape)
                                    else Modifier
                                )
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(22.dp))

            Text(
                text = "Choisir une couleur",
                style = MaterialTheme.typography.titleMedium,
                color = colors.textPrimary,
                modifier = Modifier.padding(bottom = 10.dp)
            )

            HueSliderBar(
                hue = preferences.accentHue,
                gradientColors = hueColors,
                onHueChange = onHueChange
            )

            Spacer(modifier = Modifier.height(20.dp))

            Text(
                text = "Intensité",
                style = MaterialTheme.typography.titleMedium,
                color = colors.textPrimary,
                modifier = Modifier.padding(bottom = 10.dp)
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                val lightnessSteps = listOf(0.32f, 0.42f, 0.54f, 0.67f, 0.78f, 0.88f)
                swatches.forEachIndexed { idx, swatchColor ->
                    val step = lightnessSteps[idx]
                    val selected = abs(preferences.accentLightness - step) < 0.06f
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(swatchColor)
                            .then(
                                if (selected) Modifier.border(2.dp, colors.textPrimary, RoundedCornerShape(14.dp))
                                else Modifier
                            )
                            .clickable(role = Role.Button) { onLightnessChange(step) }
                            .testTag("accent_intensity_$idx")
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            TextButton(
                onClick = onReset,
                modifier = Modifier.testTag("appearance_reset_button")
            ) {
                Text("Revenir à l'origine", color = colors.accent)
            }

            Spacer(modifier = Modifier.height(24.dp))
        }
    }
}

@Composable
private fun ThemePreviewCard(
    title: String,
    subtitle: String,
    mode: ThemeMode,
    selected: Boolean,
    accent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = CodeTheme.colors
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(18.dp))
            .clickable(role = Role.RadioButton, onClick = onClick)
            .testTag("theme_card_${mode.id}")
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(78.dp)
                .clip(RoundedCornerShape(18.dp))
                .border(
                    width = if (selected) 2.dp else 1.dp,
                    color = if (selected) colors.textPrimary else colors.border,
                    shape = RoundedCornerShape(18.dp)
                )
        ) {
            when (mode) {
                ThemeMode.NUIT -> MiniScreenMock(NuitBackground, NuitSurface, Color(0xFFF2EFE8), accent)
                ThemeMode.LIN -> MiniScreenMock(LinBackground, LinSurface, Color(0xFF2A2118), accent)
                ThemeMode.AUTO -> {
                    Row(modifier = Modifier.fillMaxSize()) {
                        Box(modifier = Modifier.weight(1f).fillMaxSize().background(NuitBackground))
                        Box(modifier = Modifier.weight(1f).fillMaxSize().background(LinBackground))
                    }
                    Surface(
                        modifier = Modifier
                            .align(Alignment.Center)
                            .size(width = 58.dp, height = 42.dp),
                        shape = RoundedCornerShape(8.dp),
                        color = Color.Transparent,
                        border = BorderStroke(1.dp, colors.border.copy(alpha = 0.6f))
                    ) {
                        Column(
                            modifier = Modifier.padding(8.dp),
                            verticalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Box(Modifier.fillMaxWidth(0.75f).height(4.dp).clip(CircleShape).background(Color(0xFF8A8890)))
                            Box(Modifier.fillMaxWidth(0.45f).height(4.dp).clip(CircleShape).background(Color(0xFF8A8890).copy(alpha = 0.6f)))
                            Box(Modifier.width(18.dp).height(6.dp).clip(CircleShape).background(accent))
                        }
                    }
                }
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            color = colors.textPrimary
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodySmall,
            color = colors.textSecondary
        )
    }
}

@Composable
private fun MiniScreenMock(bg: Color, card: Color, ink: Color, accent: Color) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(bg)
            .padding(10.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .clip(RoundedCornerShape(10.dp))
                .background(card)
                .padding(10.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Box(Modifier.fillMaxWidth(0.75f).height(4.dp).clip(CircleShape).background(ink))
            Box(Modifier.fillMaxWidth(0.45f).height(4.dp).clip(CircleShape).background(ink.copy(alpha = 0.4f)))
            Box(Modifier.width(22.dp).height(8.dp).clip(CircleShape).background(accent))
        }
    }
}

@Composable
private fun HueSliderBar(
    hue: Float,
    gradientColors: List<Color>,
    onHueChange: (Float) -> Unit
) {
    val thumbColor = hslToColor(hue, 0.7f, 0.65f)
    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(48.dp)
            .clip(RoundedCornerShape(14.dp))
            .pointerInput(Unit) {
                detectTapGestures { offset ->
                    val frac = (offset.x / size.width.toFloat()).coerceIn(0f, 1f)
                    onHueChange(frac * 360f)
                }
            }
            .pointerInput(Unit) {
                detectHorizontalDragGestures { change, _ ->
                    change.consume()
                    val frac = (change.position.x / size.width.toFloat()).coerceIn(0f, 1f)
                    onHueChange(frac * 360f)
                }
            }
            .testTag("appearance_hue_slider")
    ) {
        drawRoundRect(
            brush = Brush.horizontalGradient(gradientColors),
            cornerRadius = CornerRadius(14.dp.toPx(), 14.dp.toPx())
        )
        val x = ((hue.coerceIn(0f, 360f) / 360f) * size.width).coerceIn(6.dp.toPx(), size.width - 6.dp.toPx())
        drawRoundRect(
            color = Color.White,
            topLeft = Offset(x - 3.dp.toPx(), 2.dp.toPx()),
            size = Size(6.dp.toPx(), size.height - 4.dp.toPx()),
            cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx())
        )
        // Petit repère intérieur subtil
        drawCircle(
            color = thumbColor,
            radius = 2.dp.toPx(),
            center = Offset(x, size.height / 2f)
        )
    }
}
