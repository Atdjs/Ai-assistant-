package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.PauseCircle
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.ui.theme.AmberWarn
import com.example.ui.theme.CyanGlow
import com.example.ui.theme.CyanSoft
import com.example.ui.theme.EmeraldActive
import com.example.ui.theme.FrostWhite
import com.example.ui.theme.NavyDeep
import com.example.ui.theme.NavyGlass
import com.example.ui.theme.NavyMid
import com.example.ui.theme.RedAlert
import com.example.ui.theme.SlateIce
import com.example.ui.theme.SlateMuted
import kotlin.math.cos
import kotlin.math.sin

enum class OrbState {
    IDLE,
    LISTENING,
    THINKING,
    SPEAKING,
    PAUSED
}

@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    borderColor: Color = CyanGlow.copy(alpha = 0.28f),
    content: @Composable ColumnScope.() -> Unit
) {
    Surface(
        modifier = modifier,
        shape = MaterialTheme.shapes.medium,
        color = NavyGlass,
        border = BorderStroke(1.dp, borderColor),
        tonalElevation = 2.dp
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            content = content
        )
    }
}

@Composable
fun JarvisOrb(
    orbState: OrbState,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    orbSize: Dp = 216.dp
) {
    val infiniteTransition = rememberInfiniteTransition(label = "jarvis_orb")

    val rotationSlow by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = if (orbState == OrbState.THINKING) 2200 else 10000, easing = LinearEasing)
        ),
        label = "rotation_slow"
    )

    val rotationReverse by infiniteTransition.animateFloat(
        initialValue = 360f,
        targetValue = 0f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = if (orbState == OrbState.THINKING) 1800 else 7500, easing = LinearEasing)
        ),
        label = "rotation_reverse"
    )

    val pulsePhase by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = when (orbState) {
                    OrbState.LISTENING -> 900
                    OrbState.SPEAKING -> 650
                    OrbState.THINKING -> 1100
                    else -> 2400
                }
            ),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse_phase"
    )

    val coreColor by animateColorAsState(
        targetValue = when (orbState) {
            OrbState.IDLE -> CyanGlow
            OrbState.LISTENING -> EmeraldActive
            OrbState.THINKING -> CyanSoft
            OrbState.SPEAKING -> CyanGlow
            OrbState.PAUSED -> AmberWarn
        },
        animationSpec = spring(),
        label = "core_color"
    )

    val scaleTarget by animateFloatAsState(
        targetValue = when (orbState) {
            OrbState.LISTENING -> 1.08f
            OrbState.SPEAKING -> 1.05f
            OrbState.PAUSED -> 0.94f
            else -> 1f
        },
        animationSpec = spring(),
        label = "scale_target"
    )

    val interactionSource = remember { MutableInteractionSource() }
    val stateDesc = when (orbState) {
        OrbState.IDLE -> "Jarvis Orb Idle. Tap to speak"
        OrbState.LISTENING -> "Jarvis is listening. Tap to stop"
        OrbState.THINKING -> "Jarvis is thinking"
        OrbState.SPEAKING -> "Jarvis is speaking. Tap to stop"
        OrbState.PAUSED -> "Jarvis is paused"
    }

    Box(
        modifier = modifier
            .size(orbSize)
            .clip(CircleShape)
            .clickable(
                interactionSource = interactionSource,
                indication = ripple(bounded = false, color = coreColor),
                onClick = onClick
            )
            .testTag("jarvis_orb_button")
            .semantics { contentDescription = stateDesc },
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.size(orbSize)) {
            val center = Offset(size.width / 2f, size.height / 2f)
            val maxR = (size.minDimension / 2f) * scaleTarget.coerceAtMost(1.0f)

            // Outer ambient glow
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        coreColor.copy(alpha = 0.24f + pulsePhase * 0.14f),
                        coreColor.copy(alpha = 0.06f),
                        Color.Transparent
                    ),
                    center = center,
                    radius = maxR
                ),
                radius = maxR,
                center = center
            )

            // Ripple waves while listening or speaking
            if (orbState == OrbState.LISTENING || orbState == OrbState.SPEAKING) {
                val rippleR = maxR * (0.62f + pulsePhase * 0.34f)
                drawCircle(
                    color = coreColor.copy(alpha = (1f - pulsePhase) * 0.55f),
                    radius = rippleR,
                    center = center,
                    style = Stroke(width = 2.5.dp.toPx())
                )
            }

            // Outer orbital arc ring
            val outerArcR = maxR * 0.78f
            drawArc(
                color = coreColor.copy(alpha = 0.72f),
                startAngle = rotationSlow,
                sweepAngle = if (orbState == OrbState.THINKING) 110f else 220f,
                useCenter = false,
                topLeft = Offset(center.x - outerArcR, center.y - outerArcR),
                size = Size(outerArcR * 2f, outerArcR * 2f),
                style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round)
            )
            drawArc(
                color = coreColor.copy(alpha = 0.28f),
                startAngle = rotationSlow + 240f,
                sweepAngle = 70f,
                useCenter = false,
                topLeft = Offset(center.x - outerArcR, center.y - outerArcR),
                size = Size(outerArcR * 2f, outerArcR * 2f),
                style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round)
            )

            // Inner counter-rotating arc ring
            val innerArcR = maxR * 0.62f
            drawArc(
                color = CyanSoft.copy(alpha = if (orbState == OrbState.PAUSED) 0.3f else 0.85f),
                startAngle = rotationReverse,
                sweepAngle = if (orbState == OrbState.THINKING) 150f else 180f,
                useCenter = false,
                topLeft = Offset(center.x - innerArcR, center.y - innerArcR),
                size = Size(innerArcR * 2f, innerArcR * 2f),
                style = Stroke(width = 2.2.dp.toPx(), cap = StrokeCap.Round)
            )

            // Speaking harmonic ticks
            if (orbState == OrbState.SPEAKING || orbState == OrbState.LISTENING) {
                val tickCount = 24
                for (i in 0 until tickCount) {
                    val angleRad = Math.toRadians((i * (360f / tickCount) + rotationSlow).toDouble())
                    val dynamicBoost = if (i % 2 == 0) pulsePhase * 10.dp.toPx() else (1f - pulsePhase) * 6.dp.toPx()
                    val rStart = maxR * 0.48f
                    val rEnd = rStart + 4.dp.toPx() + dynamicBoost
                    drawLine(
                        color = coreColor.copy(alpha = 0.75f),
                        start = Offset(
                            center.x + (rStart * cos(angleRad)).toFloat(),
                            center.y + (rStart * sin(angleRad)).toFloat()
                        ),
                        end = Offset(
                            center.x + (rEnd * cos(angleRad)).toFloat(),
                            center.y + (rEnd * sin(angleRad)).toFloat()
                        ),
                        strokeWidth = 2.dp.toPx(),
                        cap = StrokeCap.Round
                    )
                }
            }

            // Central glass reactor sphere
            val coreR = maxR * (0.40f + pulsePhase * 0.04f)
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        Color.White.copy(alpha = if (orbState == OrbState.PAUSED) 0.25f else 0.75f),
                        coreColor.copy(alpha = if (orbState == OrbState.PAUSED) 0.45f else 0.92f),
                        NavyMid
                    ),
                    center = Offset(center.x - coreR * 0.2f, center.y - coreR * 0.2f),
                    radius = coreR * 1.1f
                ),
                radius = coreR,
                center = center
            )

            drawCircle(
                color = coreColor,
                radius = coreR,
                center = center,
                style = Stroke(width = 1.5.dp.toPx())
            )
        }
    }
}

@Composable
fun TelemetryHeaderBar(
    isPaused: Boolean,
    isMicActive: Boolean,
    isScreenReadingActive: Boolean,
    onTogglePause: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            StatusPill(
                label = if (isPaused) "PAUSED" else "ONLINE",
                color = if (isPaused) AmberWarn else CyanGlow,
                active = !isPaused
            )
            if (isMicActive) {
                StatusPill(
                    label = "MIC LIVE",
                    color = EmeraldActive,
                    active = true,
                    icon = {
                        Icon(
                            Icons.Filled.Mic,
                            contentDescription = "Microphone Active",
                            tint = EmeraldActive,
                            modifier = Modifier.size(13.dp)
                        )
                    }
                )
            }
            if (isScreenReadingActive) {
                StatusPill(
                    label = "READING SCREEN",
                    color = CyanSoft,
                    active = true,
                    icon = {
                        Icon(
                            Icons.Filled.Visibility,
                            contentDescription = "Screen Reading Active",
                            tint = CyanSoft,
                            modifier = Modifier.size(13.dp)
                        )
                    }
                )
            }
        }

        OutlinedButton(
            onClick = onTogglePause,
            border = BorderStroke(
                1.dp,
                if (isPaused) EmeraldActive.copy(alpha = 0.7f) else RedAlert.copy(alpha = 0.7f)
            ),
            colors = ButtonDefaults.outlinedButtonColors(
                containerColor = if (isPaused) EmeraldActive.copy(alpha = 0.14f) else RedAlert.copy(alpha = 0.14f)
            ),
            shape = RoundedCornerShape(50),
            modifier = Modifier.testTag("pause_jarvis_button")
        ) {
            Icon(
                imageVector = if (isPaused) Icons.Filled.PlayCircle else Icons.Filled.PauseCircle,
                contentDescription = if (isPaused) "Resume Jarvis" else "Pause Jarvis",
                tint = if (isPaused) EmeraldActive else RedAlert,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = if (isPaused) "Resume" else "Pause Jarvis",
                style = MaterialTheme.typography.labelLarge,
                color = if (isPaused) EmeraldActive else RedAlert
            )
        }
    }
}

@Composable
private fun StatusPill(
    label: String,
    color: Color,
    active: Boolean,
    icon: (@Composable () -> Unit)? = null
) {
    Surface(
        shape = RoundedCornerShape(50),
        color = color.copy(alpha = if (active) 0.16f else 0.08f),
        border = BorderStroke(1.dp, color.copy(alpha = 0.45f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            if (icon != null) {
                icon()
            } else {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(if (active) color else SlateMuted)
                )
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = if (active) FrostWhite else SlateIce
            )
        }
    }
}
