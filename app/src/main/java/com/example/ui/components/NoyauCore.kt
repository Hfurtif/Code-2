package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.ui.theme.AlertCoral
import com.example.ui.theme.CodeTheme
import com.example.ui.theme.JetBrainsMonoFontFamily
import kotlin.math.sin

enum class SphereState {
    IDLE,
    LISTENING,
    THINKING,
    SPEAKING,
    ACTING
}

/**
 * Cache pré-alloué pour éviter toute allocation d'objets à chaque image du Noyau.
 */
private class NoyauDrawCache {
    var lastSize = -1f
    var strokeOuter = Stroke(width = 6f, cap = StrokeCap.Round)
    var strokeMid = Stroke(width = 5f, cap = StrokeCap.Round)
    var strokeInner = Stroke(width = 4f, cap = StrokeCap.Round)
    var strokeGlow = Stroke(width = 10f, cap = StrokeCap.Round)
    var strokeWave = Stroke(width = 3f, cap = StrokeCap.Round)

    fun updateStrokes(dim: Float) {
        if (lastSize == dim) return
        lastSize = dim
        strokeOuter = Stroke(width = (dim * 0.022f).coerceIn(2.5f, 12f), cap = StrokeCap.Round)
        strokeMid = Stroke(width = (dim * 0.017f).coerceIn(2f, 9f), cap = StrokeCap.Round)
        strokeInner = Stroke(width = (dim * 0.013f).coerceIn(1.8f, 7f), cap = StrokeCap.Round)
        strokeGlow = Stroke(width = (dim * 0.036f).coerceIn(4f, 18f), cap = StrokeCap.Round)
        strokeWave = Stroke(width = (dim * 0.011f).coerceIn(1.5f, 5f), cap = StrokeCap.Round)
    }
}

private val OUTER_STARTS = floatArrayOf(0f, 118f, 232f)
private val OUTER_SWEEPS = floatArrayOf(78f, 70f, 84f)
private val MID_STARTS = floatArrayOf(28f, 148f, 268f)
private val MID_SWEEPS = floatArrayOf(66f, 76f, 58f)
private val INNER_STARTS = floatArrayOf(60f, 210f)
private val INNER_SWEEPS = floatArrayOf(96f, 88f)

/**
 * Le « Noyau » : 3 anneaux d'arcs segmentés en Canvas autour du symbole </>.
 * - IDLE : rotation très lente.
 * - LISTENING : les arcs s'écartent selon le volume du micro.
 * - THINKING : un arc lumineux tourne rapidement.
 * - SPEAKING : ondes concentriques autour du noyau.
 * - ACTING : arcs corail et nom de l'action au centre.
 */
@Composable
fun NoyauCore(
    state: SphereState,
    audioLevel: Float = 0f,
    actionLabel: String = "",
    contentDescription: String = "Noyau interactif de Code",
    onClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    accentColor: Color = CodeTheme.colors.accent,
    secondaryColor: Color = CodeTheme.colors.textSecondary,
    coralColor: Color = AlertCoral,
    centerInkColor: Color = CodeTheme.colors.textPrimary
) {
    val cache = remember { NoyauDrawCache() }
    val lifecycleOwner = LocalLifecycleOwner.current
    var isResumed by remember {
        mutableStateOf(lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED))
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            isResumed = when (event) {
                Lifecycle.Event.ON_RESUME -> true
                Lifecycle.Event.ON_PAUSE, Lifecycle.Event.ON_STOP, Lifecycle.Event.ON_DESTROY -> false
                else -> isResumed
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    var angleOuter by remember { mutableFloatStateOf(0f) }
    var angleMid by remember { mutableFloatStateOf(15f) }
    var angleInner by remember { mutableFloatStateOf(0f) }
    var elapsedSec by remember { mutableFloatStateOf(0f) }
    var frameTick by remember { mutableLongStateOf(0L) }

    LaunchedEffect(isResumed, state, audioLevel) {
        if (!isResumed) return@LaunchedEffect
        var lastNanos = 0L
        val clampedLevel = audioLevel.coerceIn(0f, 1f)
        while (true) {
            withFrameNanos { nanos ->
                if (lastNanos != 0L) {
                    val dt = ((nanos - lastNanos) / 1_000_000_000f).coerceIn(0f, 0.05f)
                    elapsedSec += dt
                    when (state) {
                        SphereState.IDLE -> {
                            angleOuter = (angleOuter + dt * 9f) % 360f
                            angleMid = (angleMid - dt * 6f + 360f) % 360f
                            angleInner = (angleInner + dt * 13f) % 360f
                        }
                        SphereState.LISTENING -> {
                            angleOuter = (angleOuter + dt * (18f + clampedLevel * 38f)) % 360f
                            angleMid = (angleMid - dt * (14f + clampedLevel * 28f) + 360f) % 360f
                            angleInner = (angleInner + dt * (24f + clampedLevel * 44f)) % 360f
                        }
                        SphereState.THINKING -> {
                            angleOuter = (angleOuter + dt * 215f) % 360f
                            angleMid = (angleMid - dt * 110f + 360f) % 360f
                            angleInner = (angleInner + dt * 155f) % 360f
                        }
                        SphereState.SPEAKING -> {
                            angleOuter = (angleOuter + dt * 26f) % 360f
                            angleMid = (angleMid - dt * 20f + 360f) % 360f
                            angleInner = (angleInner + dt * 32f) % 360f
                        }
                        SphereState.ACTING -> {
                            angleOuter = (angleOuter + dt * 88f) % 360f
                            angleMid = (angleMid - dt * 64f + 360f) % 360f
                            angleInner = (angleInner + dt * 112f) % 360f
                        }
                    }
                }
                lastNanos = nanos
                frameTick = nanos
            }
        }
    }

    val ringColor = if (state == SphereState.ACTING) coralColor else accentColor
    val clickModifier = if (onClick != null) {
        val interactionSource = remember { MutableInteractionSource() }
        modifier
            .semantics { this.contentDescription = contentDescription }
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClick = onClick
            )
    } else {
        modifier.semantics { this.contentDescription = contentDescription }
    }

    Box(
        modifier = clickModifier,
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            @Suppress("UNUSED_EXPRESSION")
            frameTick

            val dim = minOf(size.width, size.height)
            if (dim <= 2f) return@Canvas
            cache.updateStrokes(dim)

            val cx = size.width * 0.5f
            val cy = size.height * 0.5f
            val level = audioLevel.coerceIn(0f, 1f)

            // Écartement dynamique en mode écoute
            val spread = if (state == SphereState.LISTENING) {
                level * dim * 0.065f + (sin(elapsedSec * 4.5f) * 0.5f + 0.5f) * dim * 0.012f
            } else 0f

            // Ondes concentriques en mode parole
            if (state == SphereState.SPEAKING) {
                for (w in 0 until 3) {
                    val phase = (elapsedSec * 0.85f + w * 0.333f) % 1f
                    val waveR = dim * (0.16f + phase * 0.32f)
                    val waveAlpha = (1f - phase) * 0.42f
                    drawCircle(
                        color = ringColor,
                        radius = waveR,
                        center = Offset(cx, cy),
                        alpha = waveAlpha,
                        style = cache.strokeWave
                    )
                }
            }

            // Disque central discret
            drawCircle(
                color = ringColor,
                radius = dim * 0.19f,
                center = Offset(cx, cy),
                alpha = if (state == SphereState.ACTING) 0.12f else 0.07f
            )

            // Rayons des 3 anneaux segmentés
            val rOuter = (dim * 0.405f + spread).coerceAtMost(dim * 0.47f)
            val rMid = (dim * 0.325f + spread * 0.65f).coerceAtMost(dim * 0.41f)
            val rInner = (dim * 0.245f + spread * 0.3f).coerceAtMost(dim * 0.33f)

            val tlOuter = Offset(cx - rOuter, cy - rOuter)
            val szOuter = Size(rOuter * 2f, rOuter * 2f)
            val tlMid = Offset(cx - rMid, cy - rMid)
            val szMid = Size(rMid * 2f, rMid * 2f)
            val tlInner = Offset(cx - rInner, cy - rInner)
            val szInner = Size(rInner * 2f, rInner * 2f)

            if (state == SphereState.THINKING) {
                // Piste discrète + arc lumineux rapide
                drawCircle(
                    color = secondaryColor,
                    radius = rOuter,
                    center = Offset(cx, cy),
                    alpha = 0.18f,
                    style = cache.strokeOuter
                )
                drawArc(
                    color = ringColor,
                    startAngle = angleOuter,
                    sweepAngle = 72f,
                    useCenter = false,
                    topLeft = tlOuter,
                    size = szOuter,
                    alpha = 0.24f,
                    style = cache.strokeGlow
                )
                drawArc(
                    color = ringColor,
                    startAngle = angleOuter,
                    sweepAngle = 62f,
                    useCenter = false,
                    topLeft = tlOuter,
                    size = szOuter,
                    alpha = 1f,
                    style = cache.strokeOuter
                )
            } else {
                val outerAlpha = if (state == SphereState.IDLE) 0.88f else 0.96f
                for (i in 0 until OUTER_STARTS.size) {
                    drawArc(
                        color = ringColor,
                        startAngle = angleOuter + OUTER_STARTS[i],
                        sweepAngle = OUTER_SWEEPS[i],
                        useCenter = false,
                        topLeft = tlOuter,
                        size = szOuter,
                        alpha = if (i == 0) outerAlpha else outerAlpha * 0.65f,
                        style = cache.strokeOuter
                    )
                }
            }

            // Anneau intermédiaire
            val midColor = if (state == SphereState.ACTING) coralColor else secondaryColor
            val midAlpha = when (state) {
                SphereState.IDLE -> 0.45f
                SphereState.LISTENING -> 0.58f + level * 0.3f
                SphereState.ACTING -> 0.78f
                else -> 0.62f
            }
            for (i in 0 until MID_STARTS.size) {
                drawArc(
                    color = midColor,
                    startAngle = angleMid + MID_STARTS[i],
                    sweepAngle = MID_SWEEPS[i],
                    useCenter = false,
                    topLeft = tlMid,
                    size = szMid,
                    alpha = midAlpha,
                    style = cache.strokeMid
                )
            }

            // Anneau intérieur
            val innerAlpha = if (state == SphereState.LISTENING) 0.78f + level * 0.22f else 0.72f
            for (i in 0 until INNER_STARTS.size) {
                drawArc(
                    color = ringColor,
                    startAngle = angleInner + INNER_STARTS[i],
                    sweepAngle = INNER_SWEEPS[i],
                    useCenter = false,
                    topLeft = tlInner,
                    size = szInner,
                    alpha = innerAlpha,
                    style = cache.strokeInner
                )
            }
        }

        // Symbole </> ou nom de l'action (rendu Compose hors Canvas = 0 allocation par image)
        if (state == SphereState.ACTING && actionLabel.isNotBlank()) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.padding(horizontal = 24.dp)
            ) {
                Text(
                    text = "</>",
                    fontFamily = JetBrainsMonoFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.sp,
                    color = coralColor
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = actionLabel.take(22),
                    fontFamily = JetBrainsMonoFontFamily,
                    fontWeight = FontWeight.Medium,
                    fontSize = 10.sp,
                    color = centerInkColor,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        } else {
            Text(
                text = "</>",
                fontFamily = JetBrainsMonoFontFamily,
                fontWeight = FontWeight.SemiBold,
                fontSize = 24.sp,
                color = ringColor,
                letterSpacing = 1.sp
            )
        }
    }
}

/** Version statique compacte du Noyau pour les en-têtes, menus et aperçus. */
@Composable
fun MiniNoyau(
    accentColor: Color = CodeTheme.colors.accent,
    secondaryColor: Color = CodeTheme.colors.textSecondary,
    modifier: Modifier = Modifier
) {
    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val dim = minOf(size.width, size.height)
            if (dim <= 2f) return@Canvas
            val cx = size.width * 0.5f
            val cy = size.height * 0.5f
            val strokeOuter = Stroke(width = (dim * 0.065f).coerceIn(1.6f, 5f), cap = StrokeCap.Round)
            val strokeInner = Stroke(width = (dim * 0.045f).coerceIn(1.2f, 3.5f), cap = StrokeCap.Round)

            val rOuter = dim * 0.42f
            val rInner = dim * 0.28f
            val tlOuter = Offset(cx - rOuter, cy - rOuter)
            val szOuter = Size(rOuter * 2f, rOuter * 2f)
            val tlInner = Offset(cx - rInner, cy - rInner)
            val szInner = Size(rInner * 2f, rInner * 2f)

            for (i in 0 until OUTER_STARTS.size) {
                drawArc(
                    color = accentColor,
                    startAngle = OUTER_STARTS[i] - 12f,
                    sweepAngle = OUTER_SWEEPS[i],
                    useCenter = false,
                    topLeft = tlOuter,
                    size = szOuter,
                    alpha = if (i == 0) 0.95f else 0.65f,
                    style = strokeOuter
                )
            }
            for (i in 0 until INNER_STARTS.size) {
                drawArc(
                    color = secondaryColor,
                    startAngle = INNER_STARTS[i] + 18f,
                    sweepAngle = INNER_SWEEPS[i],
                    useCenter = false,
                    topLeft = tlInner,
                    size = szInner,
                    alpha = 0.65f,
                    style = strokeInner
                )
            }
        }
    }
}
