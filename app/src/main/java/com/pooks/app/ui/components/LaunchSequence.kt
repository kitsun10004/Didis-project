package com.pooks.app.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import com.pooks.app.ui.theme.BabyBlueEyes
import com.pooks.app.ui.theme.CoolCerulean
import com.pooks.app.ui.theme.MidnightBlue
import com.pooks.app.ui.theme.PooksThemeTokens
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun LaunchLoaderOverlay(
    isExiting: Boolean,
    onExitFinished: () -> Unit,
    modifier: Modifier = Modifier
) {
    val reduceMotion = PooksThemeTokens.extended.reduceMotion
    val isNight = PooksThemeTokens.extended.isNight
    val bgColor = MaterialTheme.colorScheme.background

    val disperse = remember { Animatable(0f) }
    val alphaAnim = remember { Animatable(1f) }

    val infiniteTransition = rememberInfiniteTransition(label = "launch_ring")
    val angle by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = if (reduceMotion) 4000 else 1800, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "launch_angle"
    )

    LaunchedEffect(isExiting) {
        if (isExiting) {
            if (reduceMotion) {
                alphaAnim.animateTo(0f, tween(180))
            } else {
                disperse.animateTo(1f, tween(420, easing = FastOutSlowInEasing))
                alphaAnim.animateTo(0f, tween(200))
            }
            onExitFinished()
        }
    }

    val c1 = if (isNight) Color(0xFFE8ECEF) else MidnightBlue
    val c2 = CoolCerulean
    val c3 = if (isNight) BabyBlueEyes else Color(0xFF4F759B)

    Box(
        modifier = modifier
            .fillMaxSize()
            .graphicsLayer { alpha = alphaAnim.value }
            .background(bgColor),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Canvas(modifier = Modifier.size(160.dp)) {
                val center = Offset(size.width / 2f, size.height / 2f)
                val baseRadius = size.minDimension * 0.22f
                val radius = if (reduceMotion) baseRadius else baseRadius + disperse.value * (size.minDimension * 0.65f)
                val dotRadius = 9.dp.toPx() * (1f - disperse.value * 0.35f)
                val baseDeg = if (reduceMotion) 0f else angle
                val colors = listOf(c1, c2, c3)

                for (i in 0 until 3) {
                    val rad = ((baseDeg + i * 120f) * PI / 180.0).toFloat()
                    val pos = Offset(
                        x = center.x + cos(rad) * radius,
                        y = center.y + sin(rad) * radius
                    )
                    drawCircle(
                        color = colors[i].copy(alpha = (1f - disperse.value * 0.7f).coerceIn(0f, 1f)),
                        radius = dotRadius,
                        center = pos
                    )
                }
            }
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = "Pooks",
                style = MaterialTheme.typography.displayMedium,
                color = MaterialTheme.colorScheme.onBackground.copy(alpha = (1f - disperse.value).coerceIn(0f, 1f))
            )
        }
    }
}
