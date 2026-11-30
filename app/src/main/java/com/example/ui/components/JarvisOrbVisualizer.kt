package com.example.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.example.data.JarvisOrbState
import com.example.ui.theme.JarvisAmber
import com.example.ui.theme.JarvisCyan
import com.example.ui.theme.JarvisElectricBlue
import com.example.ui.theme.JarvisEmerald
import com.example.ui.theme.JarvisSurfaceNavy
import kotlin.math.sin

@Composable
fun JarvisOrbVisualizer(
    orbState: JarvisOrbState,
    audioLevel: Float,
    micMuted: Boolean,
    onOrbClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val infiniteTransition = rememberInfiniteTransition(label = "jarvis_orb_anim")
    val outerRotation by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 12000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "outer_rot"
    )
    val innerRotation by infiniteTransition.animateFloat(
        initialValue = 360f,
        targetValue = 0f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 7000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "inner_rot"
    )
    val pulse by infiniteTransition.animateFloat(
        initialValue = 0.92f,
        targetValue = 1.08f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1400),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse"
    )
    val wavePhase by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = (2f * Math.PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 900, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "wave_phase"
    )

    val animatedLevel by animateFloatAsState(
        targetValue = audioLevel.coerceIn(0f, 1f),
        animationSpec = spring(stiffness = 400f),
        label = "audio_level"
    )

    val primaryGlow = when (orbState) {
        JarvisOrbState.LISTENING -> JarvisEmerald
        JarvisOrbState.THINKING -> JarvisAmber
        JarvisOrbState.SYNTHESIZING -> JarvisElectricBlue
        JarvisOrbState.SPEAKING -> JarvisCyan
        JarvisOrbState.WAKE_ARMED -> JarvisElectricBlue
        JarvisOrbState.STANDBY -> JarvisCyan
    }

    val stateLabel = when {
        micMuted && orbState == JarvisOrbState.STANDBY -> "MIC MUTED"
        orbState == JarvisOrbState.LISTENING -> "LISTENING..."
        orbState == JarvisOrbState.THINKING -> "PROCESSING..."
        orbState == JarvisOrbState.SYNTHESIZING -> "SYNTHESIZING VOICE..."
        orbState == JarvisOrbState.SPEAKING -> "JARVIS SPEAKING"
        orbState == JarvisOrbState.WAKE_ARMED -> "WAKE ARMED: \"HEY JARVIS\""
        else -> "TAP CORE TO SPEAK"
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .size(196.dp)
                .clip(CircleShape)
                .clickable(onClick = onOrbClick)
                .testTag("jarvis_orb_button")
                .semantics {
                    contentDescription = "Jarvis core visualizer, $stateLabel"
                },
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val center = Offset(size.width / 2f, size.height / 2f)
                val maxRadius = size.minDimension / 2f

                // Ambient radial glow
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            primaryGlow.copy(alpha = 0.24f + animatedLevel * 0.22f),
                            JarvisElectricBlue.copy(alpha = 0.08f),
                            Color.Transparent
                        ),
                        center = center,
                        radius = maxRadius
                    ),
                    radius = maxRadius,
                    center = center
                )

                // Outer segmented HUD ring
                val outerRadius = maxRadius * 0.88f
                val outerArcSize = Size(outerRadius * 2f, outerRadius * 2f)
                val outerTopLeft = Offset(center.x - outerRadius, center.y - outerRadius)
                for (i in 0 until 4) {
                    drawArc(
                        color = primaryGlow.copy(alpha = 0.65f),
                        startAngle = outerRotation + i * 90f,
                        sweepAngle = 58f,
                        useCenter = false,
                        topLeft = outerTopLeft,
                        size = outerArcSize,
                        style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round)
                    )
                }

                // Middle reactive ring
                val midRadius = maxRadius * (0.71f + animatedLevel * 0.06f) * (if (orbState != JarvisOrbState.STANDBY) pulse else 1f)
                val midSize = Size(midRadius * 2f, midRadius * 2f)
                val midTopLeft = Offset(center.x - midRadius, center.y - midRadius)
                drawArc(
                    color = JarvisElectricBlue.copy(alpha = 0.85f),
                    startAngle = innerRotation,
                    sweepAngle = 140f,
                    useCenter = false,
                    topLeft = midTopLeft,
                    size = midSize,
                    style = Stroke(width = 4.dp.toPx(), cap = StrokeCap.Round)
                )
                drawArc(
                    color = primaryGlow.copy(alpha = 0.9f),
                    startAngle = innerRotation + 180f,
                    sweepAngle = 120f,
                    useCenter = false,
                    topLeft = midTopLeft,
                    size = midSize,
                    style = Stroke(width = 4.dp.toPx(), cap = StrokeCap.Round)
                )

                // Inner glowing ring
                val coreRingRadius = maxRadius * 0.50f
                drawCircle(
                    color = primaryGlow.copy(alpha = 0.35f),
                    radius = coreRingRadius,
                    center = center,
                    style = Stroke(width = 2.dp.toPx())
                )
            }

            // Center icon core
            Box(
                modifier = Modifier
                    .size(76.dp)
                    .clip(CircleShape)
                    .background(
                        Brush.radialGradient(
                            colors = listOf(
                                primaryGlow.copy(alpha = 0.32f),
                                JarvisSurfaceNavy
                            )
                        )
                    ),
                contentAlignment = Alignment.Center
            ) {
                if (orbState == JarvisOrbState.SYNTHESIZING) {
                    CircularProgressIndicator(
                        color = primaryGlow,
                        strokeWidth = 3.dp,
                        modifier = Modifier
                            .size(34.dp)
                            .testTag("voice_synthesizing_indicator")
                    )
                } else {
                    val icon = when {
                        micMuted && orbState == JarvisOrbState.STANDBY -> Icons.Default.MicOff
                        orbState == JarvisOrbState.LISTENING -> Icons.Default.GraphicEq
                        orbState == JarvisOrbState.THINKING -> Icons.Default.Psychology
                        orbState == JarvisOrbState.SPEAKING -> Icons.AutoMirrored.Filled.VolumeUp
                        else -> Icons.Default.Mic
                    }
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = primaryGlow,
                        modifier = Modifier.size(34.dp)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        // Live voice waveform bars
        VoiceWaveformBars(
            isActive = orbState == JarvisOrbState.LISTENING ||
                orbState == JarvisOrbState.SPEAKING ||
                orbState == JarvisOrbState.THINKING ||
                orbState == JarvisOrbState.SYNTHESIZING,
            level = animatedLevel,
            phase = wavePhase,
            accentColor = primaryGlow,
            modifier = Modifier
                .fillMaxWidth(0.72f)
                .height(26.dp)
        )

        Spacer(modifier = Modifier.height(6.dp))

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(horizontal = 12.dp)
        ) {
            if (orbState == JarvisOrbState.SYNTHESIZING) {
                CircularProgressIndicator(
                    color = primaryGlow,
                    strokeWidth = 2.dp,
                    modifier = Modifier.size(14.dp)
                )
            }
            Text(
                text = stateLabel,
                style = MaterialTheme.typography.titleSmall,
                color = primaryGlow
            )
        }
    }
}

@Composable
private fun VoiceWaveformBars(
    isActive: Boolean,
    level: Float,
    phase: Float,
    accentColor: Color,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val barCount = 24
        val spacing = 4.dp.toPx()
        val totalSpacing = spacing * (barCount - 1)
        val barWidth = ((size.width - totalSpacing) / barCount).coerceAtLeast(2.dp.toPx())
        val centerY = size.height / 2f

        for (i in 0 until barCount) {
            val normalizedPos = i.toFloat() / barCount.toFloat()
            val envelope = sin(normalizedPos * Math.PI).toFloat()
            val dynamicWave = if (isActive) {
                val osc = kotlin.math.abs(sin(phase + i * 0.55f))
                (0.20f + (0.35f + level * 0.65f) * osc * envelope).coerceIn(0.12f, 1f)
            } else {
                (0.12f + 0.14f * envelope).coerceIn(0.12f, 0.30f)
            }

            val barHeight = size.height * dynamicWave
            val x = i * (barWidth + spacing)
            val top = centerY - barHeight / 2f
            drawRoundRect(
                color = accentColor.copy(alpha = if (isActive) 0.85f else 0.35f),
                topLeft = Offset(x, top),
                size = Size(barWidth, barHeight),
                cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f)
            )
        }
    }
}
