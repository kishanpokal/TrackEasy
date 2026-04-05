package com.kishan.trackeasy.ai.ui

import com.kishan.trackeasy.ai.ui.*
import com.kishan.trackeasy.ai.viewmodel.*
import com.kishan.trackeasy.ai.engine.*
import com.kishan.trackeasy.ai.model.*
import com.kishan.trackeasy.ai.system.*
import com.kishan.trackeasy.ai.legacy.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import kotlin.math.*

@Composable
fun AiLogoAnimation(modifier: Modifier = Modifier, isThinking: Boolean = false) {
    val infiniteTransition = rememberInfiniteTransition(label = "ai_advanced")

    // â”€â”€ Core pulse â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€
    val pulse by
            infiniteTransition.animateFloat(
                    initialValue = if (isThinking) 0.85f else 0.95f,
                    targetValue = if (isThinking) 1.15f else 1.05f,
                    animationSpec =
                            infiniteRepeatable(
                                    animation =
                                            tween(
                                                    if (isThinking) 500 else 2200,
                                                    easing = FastOutSlowInEasing
                                            ),
                                    repeatMode = RepeatMode.Reverse
                            ),
                    label = "pulse"
            )

    // â”€â”€ Ring rotations â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€
    val rotation1 by
            infiniteTransition.animateFloat(
                    initialValue = 0f,
                    targetValue = 360f,
                    animationSpec =
                            infiniteRepeatable(
                                    animation =
                                            tween(
                                                    if (isThinking) 2000 else 8000,
                                                    easing = LinearEasing
                                            )
                            ),
                    label = "rot1"
            )
    val rotation2 by
            infiniteTransition.animateFloat(
                    initialValue = 360f,
                    targetValue = 0f,
                    animationSpec =
                            infiniteRepeatable(
                                    animation =
                                            tween(
                                                    if (isThinking) 3000 else 11000,
                                                    easing = LinearEasing
                                            )
                            ),
                    label = "rot2"
            )
    val rotation3 by
            infiniteTransition.animateFloat(
                    initialValue = 45f,
                    targetValue = 405f,
                    animationSpec =
                            infiniteRepeatable(
                                    animation =
                                            tween(
                                                    if (isThinking) 4500 else 16000,
                                                    easing = LinearEasing
                                            )
                            ),
                    label = "rot3"
            )

    // â”€â”€ Neural arc rotation â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€
    val neuralRotation by
            infiniteTransition.animateFloat(
                    initialValue = 0f,
                    targetValue = 360f,
                    animationSpec =
                            infiniteRepeatable(
                                    animation =
                                            tween(
                                                    if (isThinking) 1800 else 6000,
                                                    easing = LinearEasing
                                            )
                            ),
                    label = "neuralRot"
            )

    // â”€â”€ Energy wave progress â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€
    val waveProgress by
            infiniteTransition.animateFloat(
                    initialValue = 0f,
                    targetValue = 1f,
                    animationSpec =
                            infiniteRepeatable(
                                    animation =
                                            tween(
                                                    if (isThinking) 1200 else 2800,
                                                    easing = LinearEasing
                                            )
                            ),
                    label = "wave"
            )

    // â”€â”€ Core glow breathe â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€
    val coreAlpha by
            infiniteTransition.animateFloat(
                    initialValue = 0.5f,
                    targetValue = 1f,
                    animationSpec =
                            infiniteRepeatable(
                                    animation =
                                            tween(
                                                    if (isThinking) 400 else 1600,
                                                    easing = FastOutSlowInEasing
                                            ),
                                    repeatMode = RepeatMode.Reverse
                            ),
                    label = "coreAlpha"
            )

    // â”€â”€ Particle orbit phase â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€
    val particlePhase by
            infiniteTransition.animateFloat(
                    initialValue = 0f,
                    targetValue = (2 * PI).toFloat(),
                    animationSpec =
                            infiniteRepeatable(
                                    animation =
                                            tween(
                                                    if (isThinking) 2500 else 7000,
                                                    easing = LinearEasing
                                            )
                            ),
                    label = "particlePhase"
            )

    // â”€â”€ Hex spin â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€
    val hexRotation by
            infiniteTransition.animateFloat(
                    initialValue = 0f,
                    targetValue = 60f, // one face = 60Â°
                    animationSpec =
                            infiniteRepeatable(
                                    animation =
                                            tween(
                                                    if (isThinking) 3000 else 9000,
                                                    easing = FastOutSlowInEasing
                                            ),
                                    repeatMode = RepeatMode.Reverse
                            ),
                    label = "hexRot"
            )

    // â”€â”€ Colors â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€
    val primary = MaterialTheme.colorScheme.primary
    val secondary = MaterialTheme.colorScheme.tertiary ?: MaterialTheme.colorScheme.secondary
    val accent = Color(0xFF00E5FF) // cyan spark
    val warm = Color(0xFFFF6B35) // orange ember (thinking highlight)

    Box(modifier = modifier) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val cx = size.width / 2f
            val cy = size.height / 2f
            val center = Offset(cx, cy)
            val minD = size.minDimension
            val base = (minD / 2f) * 0.55f * pulse // base orbit radius

            // â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”
            // 1. EXPANDING ENERGY RINGS (ripple outward)
            // â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”
            for (i in 0 until 3) {
                val progress = (waveProgress + i / 3f) % 1f
                val rRadius = base * (1.1f + progress * 1.0f)
                val alpha = (1f - progress) * 0.35f
                drawCircle(
                        color = accent.copy(alpha = alpha),
                        radius = rRadius,
                        center = center,
                        style = Stroke(width = minD * 0.012f * (1f - progress * 0.6f))
                )
            }

            // â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”
            // 2. OUTER DASHED ORBIT (slow counter-rotation)
            // â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”
            rotate(rotation3, center) {
                drawCircle(
                        brush =
                                Brush.sweepGradient(
                                        colors =
                                                listOf(
                                                        secondary.copy(alpha = 0f),
                                                        secondary.copy(alpha = 0.6f),
                                                        primary.copy(alpha = 0.6f),
                                                        secondary.copy(alpha = 0f)
                                                ),
                                        center = center
                                ),
                        radius = base * 1.65f,
                        center = center,
                        style =
                                Stroke(
                                        width = minD * 0.025f,
                                        pathEffect =
                                                PathEffect.dashPathEffect(
                                                        floatArrayOf(minD * 0.07f, minD * 0.04f),
                                                        phase = 0f
                                                )
                                )
                )
                // dots on the outer ring
                for (i in 0 until 6) {
                    val a = Math.toRadians((i * 60.0))
                    drawCircle(
                            color = secondary.copy(alpha = 0.7f),
                            radius = minD * 0.022f,
                            center =
                                    Offset(
                                            x = cx + (base * 1.65f * cos(a)).toFloat(),
                                            y = cy + (base * 1.65f * sin(a)).toFloat()
                                    )
                    )
                }
            }

            // â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”
            // 3. MAIN SWEEP RING (primary rotation)
            // â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”
            rotate(rotation1, center) {
                drawCircle(
                        brush =
                                Brush.sweepGradient(
                                        colors =
                                                listOf(
                                                        primary.copy(alpha = 0f),
                                                        primary.copy(alpha = 0.9f),
                                                        accent,
                                                        primary.copy(alpha = 0.9f),
                                                        primary.copy(alpha = 0f)
                                                ),
                                        center = center
                                ),
                        radius = base,
                        center = center,
                        style = Stroke(width = minD * 0.07f)
                )
                // Three bright orbiting nodes
                for (i in 0 until 3) {
                    val a = Math.toRadians((i * 120.0))
                    val nodeCenter =
                            Offset(
                                    x = cx + (base * cos(a)).toFloat(),
                                    y = cy + (base * sin(a)).toFloat()
                            )
                    // glow halo
                    drawCircle(
                            color = accent.copy(alpha = 0.25f),
                            radius = minD * 0.065f,
                            center = nodeCenter
                    )
                    // solid node
                    drawCircle(color = accent, radius = minD * 0.035f, center = nodeCenter)
                }
            }

            // â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”
            // 4. SECONDARY RING (reverse rotation, thinner)
            // â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”
            rotate(rotation2, center) {
                drawCircle(
                        brush =
                                Brush.sweepGradient(
                                        colors =
                                                listOf(
                                                        secondary.copy(alpha = 0f),
                                                        secondary,
                                                        warm.copy(
                                                                alpha = if (isThinking) 1f else 0.4f
                                                        ),
                                                        secondary,
                                                        secondary.copy(alpha = 0f)
                                                ),
                                        center = center
                                ),
                        radius = base * 1.28f,
                        center = center,
                        style = Stroke(width = minD * 0.04f)
                )
                // Two opposing nodes
                for (i in 0 until 2) {
                    val a = Math.toRadians((i * 180.0))
                    drawCircle(
                            color = if (isThinking) warm else secondary,
                            radius = minD * 0.028f,
                            center =
                                    Offset(
                                            x = cx + (base * 1.28f * cos(a)).toFloat(),
                                            y = cy + (base * 1.28f * sin(a)).toFloat()
                                    )
                    )
                }
            }

            // â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”
            // 5. NEURAL NETWORK ARCS  (5 nodes â†’ all-pairs arcs)
            // â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”
            val neuralR = base * 0.62f
            val nodeCount = 5
            val neuralNodes =
                    (0 until nodeCount).map { i ->
                        val a = Math.toRadians(neuralRotation + i * (360.0 / nodeCount))
                        Offset(
                                x = cx + (neuralR * cos(a)).toFloat(),
                                y = cy + (neuralR * sin(a)).toFloat()
                        )
                    }
            // Arcs between every pair
            for (i in 0 until nodeCount) {
                for (j in i + 1 until nodeCount) {
                    val brighten = if (isThinking) 0.55f else 0.25f
                    drawLine(
                            brush =
                                    Brush.linearGradient(
                                            colors =
                                                    listOf(
                                                            primary.copy(alpha = brighten),
                                                            accent.copy(alpha = brighten * 1.4f),
                                                            primary.copy(alpha = brighten)
                                                    ),
                                            start = neuralNodes[i],
                                            end = neuralNodes[j]
                                    ),
                            start = neuralNodes[i],
                            end = neuralNodes[j],
                            strokeWidth = minD * 0.012f
                    )
                }
            }
            // Neural node dots
            for (node in neuralNodes) {
                drawCircle(
                        color = primary.copy(alpha = 0.9f),
                        radius = minD * 0.022f,
                        center = node
                )
                drawCircle(color = accent.copy(alpha = 0.4f), radius = minD * 0.038f, center = node)
            }

            // â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”
            // 6. INNER HEXAGON (rotates gently)
            // â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”
            val hexR = base * 0.40f
            val hexPath =
                    Path().apply {
                        for (i in 0 until 6) {
                            val a = Math.toRadians(hexRotation + i * 60.0)
                            val px = cx + (hexR * cos(a)).toFloat()
                            val py = cy + (hexR * sin(a)).toFloat()
                            if (i == 0) moveTo(px, py) else lineTo(px, py)
                        }
                        close()
                    }
            drawPath(
                    path = hexPath,
                    brush =
                            Brush.linearGradient(
                                    colors =
                                            listOf(
                                                    primary.copy(alpha = 0.35f),
                                                    secondary.copy(alpha = 0.35f)
                                            ),
                                    start = Offset(cx - hexR, cy - hexR),
                                    end = Offset(cx + hexR, cy + hexR)
                            )
            )
            drawPath(
                    path = hexPath,
                    color = accent.copy(alpha = 0.6f),
                    style = Stroke(width = minD * 0.018f)
            )

            // â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”
            // 7. FLOATING MICRO-PARTICLES  (8 particles in loose orbit)
            // â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”
            val particleCount = 8
            for (i in 0 until particleCount) {
                val baseAngle = particlePhase + i * (2 * PI / particleCount).toFloat()
                val wobble = sin(particlePhase * 3f + i * 1.3f) * 0.12f
                val pRadius = base * (1.42f + wobble)
                val particleCenter =
                        Offset(
                                x = cx + (pRadius * cos(baseAngle)).toFloat(),
                                y = cy + (pRadius * sin(baseAngle)).toFloat()
                        )
                val particleAlpha = 0.4f + 0.5f * ((sin(particlePhase * 2 + i.toFloat()) + 1f) / 2f)
                drawCircle(
                        color =
                                if (i % 2 == 0) accent.copy(alpha = particleAlpha)
                                else primary.copy(alpha = particleAlpha * 0.8f),
                        radius = minD * 0.016f,
                        center = particleCenter
                )
            }

            // â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”
            // 8. CORE  (radial gradient + multi-layer glow)
            // â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”
            val coreR = hexR * 0.55f
            // outer glow
            drawCircle(
                    brush =
                            Brush.radialGradient(
                                    colors =
                                            listOf(
                                                    accent.copy(alpha = coreAlpha * 0.45f),
                                                    Color.Transparent
                                            ),
                                    center = center,
                                    radius = coreR * 2.8f
                            ),
                    radius = coreR * 2.8f,
                    center = center
            )
            // mid halo
            drawCircle(
                    brush =
                            Brush.radialGradient(
                                    colors =
                                            listOf(
                                                    primary.copy(alpha = coreAlpha * 0.7f),
                                                    Color.Transparent
                                            ),
                                    center = center,
                                    radius = coreR * 1.6f
                            ),
                    radius = coreR * 1.6f,
                    center = center
            )
            // solid core
            drawCircle(
                    brush =
                            Brush.radialGradient(
                                    colors =
                                            listOf(
                                                    Color.White.copy(alpha = coreAlpha * 0.95f),
                                                    accent.copy(alpha = coreAlpha * 0.9f),
                                                    primary
                                            ),
                                    center = center,
                                    radius = coreR
                            ),
                    radius = coreR,
                    center = center
            )

            // â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”
            // 9. THINKING indicator: rapid inner spark lines
            // â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”â”
            if (isThinking) {
                val sparkCount = 6
                for (i in 0 until sparkCount) {
                    val a = Math.toRadians(rotation1 * 1.5f + i * (360.0 / sparkCount))
                    val inner = coreR * 1.1f
                    val outer = coreR * 2.2f
                    drawLine(
                            brush =
                                    Brush.linearGradient(
                                            colors =
                                                    listOf(
                                                            Color.Transparent,
                                                            warm.copy(alpha = 0.85f),
                                                            Color.Transparent
                                                    ),
                                            start =
                                                    Offset(
                                                            cx + (inner * cos(a)).toFloat(),
                                                            cy + (inner * sin(a)).toFloat()
                                                    ),
                                            end =
                                                    Offset(
                                                            cx + (outer * cos(a)).toFloat(),
                                                            cy + (outer * sin(a)).toFloat()
                                                    )
                                    ),
                            start =
                                    Offset(
                                            cx + (inner * cos(a)).toFloat(),
                                            cy + (inner * sin(a)).toFloat()
                                    ),
                            end =
                                    Offset(
                                            cx + (outer * cos(a)).toFloat(),
                                            cy + (outer * sin(a)).toFloat()
                                    ),
                            strokeWidth = minD * 0.018f,
                            cap = StrokeCap.Round
                    )
                }
            }
        }
    }
}

