package com.pooks.app.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.pooks.app.ui.theme.CoolCerulean
import com.pooks.app.ui.theme.MidnightBlue
import com.pooks.app.ui.theme.PooksThemeTokens

/**
 * Triangular loader: three dots in Midnight Blue and Cool Cerulean linked by a traveling light pulse.
 * Displayed after 1.5 s of book info loading.
 */
@Composable
fun TriangularPulseLoader(modifier: Modifier = Modifier) {
    val reduceMotion = PooksThemeTokens.extended.reduceMotion
    val isNight = PooksThemeTokens.extended.isNight
    val primaryDot = if (isNight) Color(0xFFE8ECEF) else MidnightBlue
    val accentDot = CoolCerulean

    val transition = rememberInfiniteTransition(label = "tri_pulse")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = 3f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = if (reduceMotion) 3200 else 1600, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "pulse_phase"
    )

    Canvas(
        modifier = modifier
            .size(72.dp)
            .semantics { contentDescription = "Loading book details" }
    ) {
        val cx = size.width / 2f
        val cy = size.height / 2f + 4.dp.toPx()
        val r = size.minDimension * 0.34f
        val p0 = Offset(cx, cy - r)
        val p1 = Offset(cx + r * 0.88f, cy + r * 0.56f)
        val p2 = Offset(cx - r * 0.88f, cy + r * 0.56f)
        val points = listOf(p0, p1, p2)

        // Base triangle edges
        for (i in 0 until 3) {
            val a = points[i]
            val b = points[(i + 1) % 3]
            drawLine(
                color = accentDot.copy(alpha = 0.28f),
                start = a,
                end = b,
                strokeWidth = 2.dp.toPx(),
                cap = StrokeCap.Round
            )
        }

        // Traveling light pulse along current edge
        if (!reduceMotion) {
            val edgeIndex = phase.toInt().coerceIn(0, 2)
            val t = phase - edgeIndex
            val start = points[edgeIndex]
            val end = points[(edgeIndex + 1) % 3]
            val pulsePos = Offset(
                x = start.x + (end.x - start.x) * t,
                y = start.y + (end.y - start.y) * t
            )
            drawLine(
                color = accentDot.copy(alpha = 0.72f),
                start = start,
                end = pulsePos,
                strokeWidth = 2.6.dp.toPx(),
                cap = StrokeCap.Round
            )
            drawCircle(
                color = accentDot.copy(alpha = 0.32f),
                radius = 7.dp.toPx(),
                center = pulsePos
            )
            drawCircle(
                color = primaryDot,
                radius = 3.2.dp.toPx(),
                center = pulsePos
            )
        }

        // Three corner dots in Midnight Blue & Cool Cerulean
        drawCircle(color = primaryDot, radius = 5.5.dp.toPx(), center = p0)
        drawCircle(color = accentDot, radius = 5.5.dp.toPx(), center = p1)
        drawCircle(color = primaryDot, radius = 5.5.dp.toPx(), center = p2)
    }
}
