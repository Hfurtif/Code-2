package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.ui.theme.CodeTheme
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

enum class SphereState {
    IDLE,
    LISTENING,
    THINKING,
    SPEAKING,
    ACTING
}

/**
 * Données pré-allouées pour 900 particules sur une sphère de Fibonacci.
 * Aucune allocation d'objet n'est effectuée pendant la boucle de dessin à 60 fps.
 */
private class SphereBuffer(val count: Int) {
    val baseX = FloatArray(count)
    val baseY = FloatArray(count)
    val baseZ = FloatArray(count)
    val baseSize = FloatArray(count)
    val isGold = BooleanArray(count)
    val phase = FloatArray(count)

    val projX = FloatArray(count)
    val projY = FloatArray(count)
    val projZ = FloatArray(count)
    val projAlpha = FloatArray(count)
    val projRadius = FloatArray(count)
    val order = IntArray(count)

    init {
        val goldenAngle = (PI * (3.0 - sqrt(5.0))).toFloat()
        for (i in 0 until count) {
            val y = 1f - (i.toFloat() / (count - 1).toFloat()) * 2f
            val ringRadius = sqrt((1f - y * y).coerceAtLeast(0f))
            val theta = goldenAngle * i
            baseX[i] = cos(theta) * ringRadius
            baseY[i] = y
            baseZ[i] = sin(theta) * ringRadius

            // Pseudo-aléatoire déterministe sans allocation Random
            val hash = ((i * 2654435761L) ushr 16) and 0xFF
            isGold[i] = hash < 34 // ~13% de points dorés chaleureux
            baseSize[i] = if (isGold[i]) {
                1.15f + (hash % 5) * 0.14f
            } else {
                0.78f + (hash % 6) * 0.11f
            }
            phase[i] = (hash / 255f) * (2f * PI.toFloat())
            order[i] = i
        }
    }

    /** Tri par insertion rapide sur l'ordre Z (quasi-trié d'une image à l'autre = O(n)). */
    fun sortBackToFront() {
        for (i in 1 until count) {
            val keyIdx = order[i]
            val keyZ = projZ[keyIdx]
            var j = i - 1
            while (j >= 0 && projZ[order[j]] > keyZ) {
                order[j + 1] = order[j]
                j--
            }
            order[j + 1] = keyIdx
        }
    }
}

@Composable
fun ParticleSphere(
    state: SphereState,
    audioLevel: Float = 0f,
    contentDescription: String = "Sphère interactive de Code",
    onClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    particleCount: Int = 900,
    dotPrimaryColor: Color = CodeTheme.colors.sphereDotPrimary,
    dotGoldColor: Color = CodeTheme.colors.sphereDotGold,
    accentColor: Color = CodeTheme.colors.accent
) {
    val buffer = remember(particleCount) { SphereBuffer(particleCount) }
    val lifecycleOwner = LocalLifecycleOwner.current
    var isResumed by remember { mutableStateOf(lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) }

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

    var angleY by remember { mutableStateOf(0f) }
    var angleX by remember { mutableStateOf(0.24f) }
    var elapsedSec by remember { mutableStateOf(0f) }
    var frameTick by remember { mutableLongStateOf(0L) }

    LaunchedEffect(isResumed, state, audioLevel) {
        if (!isResumed) return@LaunchedEffect
        var lastNanos = 0L
        while (true) {
            withFrameNanos { nanos ->
                if (lastNanos != 0L) {
                    val dt = ((nanos - lastNanos) / 1_000_000_000f).coerceIn(0f, 0.05f)
                    elapsedSec += dt
                    val speedY = when (state) {
                        SphereState.IDLE -> 0.22f
                        SphereState.LISTENING -> 0.36f + audioLevel * 0.6f
                        SphereState.THINKING -> 1.75f
                        SphereState.SPEAKING -> 0.48f
                        SphereState.ACTING -> 1.1f
                    }
                    angleY += dt * speedY
                    angleX = 0.22f + sin(elapsedSec * if (state == SphereState.THINKING) 1.4f else 0.42f) * 0.14f
                }
                lastNanos = nanos
                frameTick = nanos
            }
        }
    }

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

    // Couleurs d'état pré-calculées hors boucle de particules
    val activeTint = when (state) {
        SphereState.IDLE -> dotPrimaryColor
        SphereState.LISTENING -> accentColor
        SphereState.THINKING -> accentColor
        SphereState.SPEAKING -> dotPrimaryColor
        SphereState.ACTING -> accentColor
    }

    Canvas(modifier = clickModifier) {
        // Lecture explicite pour invalider à chaque image quand l'écran est visible
        @Suppress("UNUSED_EXPRESSION")
        frameTick

        val cx = size.width * 0.5f
        val cy = size.height * 0.5f
        val baseRadius = (minOf(size.width, size.height) * 0.43f)
        if (baseRadius <= 1f) return@Canvas

        val cosY = cos(angleY)
        val sinY = sin(angleY)
        val cosX = cos(angleX)
        val sinX = sin(angleX)

        val breathScale = when (state) {
            SphereState.IDLE -> 1f + sin(elapsedSec * 1.15f) * 0.018f
            SphereState.LISTENING -> 1.02f + audioLevel.coerceIn(0f, 1f) * 0.14f + sin(elapsedSec * 3.8f) * 0.02f
            SphereState.THINKING -> 0.94f + sin(elapsedSec * 4.5f) * 0.03f
            SphereState.SPEAKING -> 1f + sin(elapsedSec * 3.0f) * 0.035f
            SphereState.ACTING -> 0.98f + sin(elapsedSec * 5.2f) * 0.04f
        }

        val cameraDist = 3.2f
        val densityScale = (baseRadius / 120f).coerceIn(0.45f, 1.5f)

        for (i in 0 until buffer.count) {
            var x = buffer.baseX[i]
            var y = buffer.baseY[i]
            var z = buffer.baseZ[i]

            // Ondulation harmonique quand Code parle ou écoute
            val ripple = when (state) {
                SphereState.SPEAKING -> 1f + sin(y * 7.5f - elapsedSec * 6.5f) * 0.055f + sin(x * 5f + elapsedSec * 4f) * 0.02f
                SphereState.LISTENING -> 1f + sin(buffer.phase[i] + elapsedSec * 4.2f) * (0.018f + audioLevel * 0.06f)
                SphereState.ACTING -> 1f + sin(y * 9f + elapsedSec * 7f) * 0.035f
                else -> 1f
            }

            val rFactor = breathScale * ripple
            x *= rFactor
            y *= rFactor
            z *= rFactor

            // Rotation Y
            val rx = x * cosY + z * sinY
            val rz1 = -x * sinY + z * cosY
            // Rotation X
            val ry = y * cosX - rz1 * sinX
            val rz = y * sinX + rz1 * cosX

            val perspective = cameraDist / (cameraDist - rz)
            buffer.projX[i] = cx + rx * baseRadius * perspective
            buffer.projY[i] = cy + ry * baseRadius * perspective
            buffer.projZ[i] = rz

            val depthNorm = ((rz + 1.15f) / 2.3f).coerceIn(0f, 1f)
            buffer.projAlpha[i] = 0.16f + depthNorm * 0.82f
            buffer.projRadius[i] = (buffer.baseSize[i] * 1.9f * perspective * densityScale).coerceAtLeast(0.75f)
        }

        buffer.sortBackToFront()

        for (k in 0 until buffer.count) {
            val idx = buffer.order[k]
            val color = if (buffer.isGold[idx]) dotGoldColor else activeTint
            drawCircle(
                color = color,
                radius = buffer.projRadius[idx],
                center = Offset(buffer.projX[idx], buffer.projY[idx]),
                alpha = buffer.projAlpha[idx]
            )
        }
    }
}

@Composable
fun MiniParticleSphere(
    accentColor: Color = CodeTheme.colors.accent,
    goldColor: Color = CodeTheme.colors.sphereDotGold,
    modifier: Modifier = Modifier
) {
    val buffer = remember { SphereBuffer(260) }
    Canvas(modifier = modifier) {
        val cx = size.width * 0.5f
        val cy = size.height * 0.5f
        val baseRadius = minOf(size.width, size.height) * 0.44f
        if (baseRadius <= 1f) return@Canvas
        val cosY = cos(0.55f)
        val sinY = sin(0.55f)
        val cosX = cos(0.28f)
        val sinX = sin(0.28f)
        val cameraDist = 3.2f
        val dotScale = (baseRadius / 42f).coerceIn(0.45f, 1.3f)

        for (i in 0 until buffer.count) {
            val x = buffer.baseX[i]
            val y = buffer.baseY[i]
            val z = buffer.baseZ[i]
            val rx = x * cosY + z * sinY
            val rz1 = -x * sinY + z * cosY
            val ry = y * cosX - rz1 * sinX
            val rz = y * sinX + rz1 * cosX
            val perspective = cameraDist / (cameraDist - rz)
            val depthNorm = ((rz + 1f) / 2f).coerceIn(0f, 1f)
            val col = if (buffer.isGold[i]) goldColor else accentColor
            drawCircle(
                color = col,
                radius = (buffer.baseSize[i] * 1.1f * perspective * dotScale).coerceAtLeast(0.65f),
                center = Offset(cx + rx * baseRadius * perspective, cy + ry * baseRadius * perspective),
                alpha = 0.22f + depthNorm * 0.78f
            )
        }
    }
}
