package com.pooks.app.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.pooks.app.ui.theme.CoolCerulean
import com.pooks.app.ui.theme.CormorantGaramond
import com.pooks.app.ui.theme.PooksThemeTokens
import com.pooks.app.ui.theme.accessibleTextOn
import com.pooks.app.ui.theme.blendSpineColor
import kotlinx.coroutines.launch
import java.io.File

data class BookOpeningOrigin(
    val bookId: String,
    val title: String,
    val author: String,
    val coverUrl: String?,
    val localCoverPath: String?,
    val dominantColor: Int?,
    val originBounds: Rect,
    val fromSpine: Boolean
)

/**
 * Animates a tapped spine (3D rotation to reveal cover) or cover thumbnail smoothly to center.
 * Gently floats while info loads, fades in the triangular loader after 1.5 s, and shows Retry/Back
 * on timeout or failure. Pressing Back reverses the animation cleanly back to the shelf slot.
 */
@Composable
fun BookOpeningOverlay(
    origin: BookOpeningOrigin,
    isLoaded: Boolean,
    showTriangularLoader: Boolean,
    errorMessage: String?,
    onReadyToRevealInfo: () -> Unit,
    onRetry: () -> Unit,
    onReverseComplete: () -> Unit
) {
    val reduceMotion = PooksThemeTokens.extended.reduceMotion
    val isNight = PooksThemeTokens.extended.isNight
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val config = LocalConfiguration.current

    val screenWidthPx = with(density) { config.screenWidthDp.dp.toPx() }
    val screenHeightPx = with(density) { config.screenHeightDp.dp.toPx() }
    val targetCoverWidthPx = with(density) { 188.dp.toPx() }
    val targetCoverHeightPx = with(density) { 276.dp.toPx() }

    val progress = remember { Animatable(0f) }
    var isReversing by remember { mutableStateOf(false) }

    val floatTransition = rememberInfiniteTransition(label = "cover_float")
    val floatY by floatTransition.animateFloat(
        initialValue = -6f,
        targetValue = 6f,
        animationSpec = infiniteRepeatable(
            animation = tween(1600, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "float_y"
    )

    // Launch forward animation (~0.7s, or instant-fade under reduced motion)
    LaunchedEffect(origin.bookId) {
        if (reduceMotion) {
            progress.snapTo(1f)
        } else {
            progress.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = if (origin.fromSpine) 680 else 420, easing = FastOutSlowInEasing)
            )
        }
    }

    // As soon as BOTH loaded AND opening glide completes, transition immediately into Info Page (never stall!)
    LaunchedEffect(isLoaded, progress.value) {
        if (isLoaded && !isReversing && progress.value >= 0.96f) {
            onReadyToRevealInfo()
        }
    }

    val reverseBack: () -> Unit = {
        if (!isReversing) {
            isReversing = true
            scope.launch {
                if (reduceMotion) {
                    progress.snapTo(0f)
                } else {
                    progress.animateTo(
                        targetValue = 0f,
                        animationSpec = tween(durationMillis = 360, easing = FastOutSlowInEasing)
                    )
                }
                onReverseComplete()
            }
        }
    }

    BackHandler(enabled = !isLoaded || errorMessage != null) {
        reverseBack()
    }

    val p = progress.value
    val startBounds = if (origin.originBounds.width > 0f) origin.originBounds else Rect(
        screenWidthPx / 2f - 30f,
        screenHeightPx / 2f - 90f,
        screenWidthPx / 2f + 30f,
        screenHeightPx / 2f + 90f
    )
    val startCx = startBounds.center.x
    val startCy = startBounds.center.y
    val endCx = screenWidthPx / 2f
    val endCy = screenHeightPx * 0.36f

    val currentCx = startCx + (endCx - startCx) * p
    val currentCy = startCy + (endCy - startCy) * p + if (!reduceMotion && p > 0.95f && !isLoaded && errorMessage == null) floatY else 0f
    val currentW = startBounds.width + (targetCoverWidthPx - startBounds.width) * p
    val currentH = startBounds.height + (targetCoverHeightPx - startBounds.height) * p

    val rotationY = if (origin.fromSpine && !reduceMotion) (1f - p) * -90f else 0f
    val tiltZ = if (origin.fromSpine && !reduceMotion) kotlin.math.sin(p * Math.PI).toFloat() * -6f else 0f
    val bgAlpha = p * 0.94f

    val spineColor = blendSpineColor(origin.dominantColor, isNight)
    val coverModel: Any? = origin.localCoverPath?.let { File(it) }?.takeIf { it.exists() } ?: origin.coverUrl

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background.copy(alpha = bgAlpha))
    ) {
        // Floating cover card
        Box(
            modifier = Modifier
                .graphicsLayer {
                    translationX = currentCx - currentW / 2f
                    translationY = currentCy - currentH / 2f
                    this.rotationY = rotationY
                    this.rotationZ = tiltZ
                    cameraDistance = 12f * density.density
                }
                .width(with(density) { currentW.coerceAtLeast(1f).toDp() })
                .height(with(density) { currentH.coerceAtLeast(1f).toDp() })
                .shadow(16.dp, RoundedCornerShape(10.dp))
                .clip(RoundedCornerShape(10.dp))
                .background(spineColor),
            contentAlignment = Alignment.Center
        ) {
            if (coverModel != null) {
                AsyncImage(
                    model = coverModel,
                    contentDescription = origin.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                val tc = accessibleTextOn(spineColor)
                Column(
                    modifier = Modifier.padding(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Text(
                        text = origin.title,
                        fontFamily = CormorantGaramond,
                        fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.titleLarge,
                        color = tc,
                        textAlign = TextAlign.Center
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = origin.author,
                        style = MaterialTheme.typography.bodySmall,
                        color = tc.copy(alpha = 0.8f),
                        textAlign = TextAlign.Center
                    )
                }
            }
        }

        // Triangular pulse loader appears strictly after 1.5 s of loading
        AnimatedVisibility(
            visible = showTriangularLoader && errorMessage == null && !isReversing,
            enter = fadeIn(tween(300)),
            exit = fadeOut(tween(150)),
            modifier = Modifier
                .align(Alignment.Center)
                .padding(top = 240.dp)
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                TriangularPulseLoader()
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "Opening book...",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.72f)
                )
            }
        }

        // 10 s timeout or load error state
        AnimatedVisibility(
            visible = errorMessage != null && !isReversing,
            enter = fadeIn(tween(260)),
            exit = fadeOut(tween(150)),
            modifier = Modifier
                .align(Alignment.Center)
                .padding(top = 260.dp, start = 24.dp, end = 24.dp)
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = errorMessage ?: "Couldn't load this book",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.error,
                    textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(16.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedButton(
                        onClick = reverseBack,
                        modifier = Modifier.testTag("opening_back_button")
                    ) {
                        Text("Back")
                    }
                    Button(
                        onClick = onRetry,
                        modifier = Modifier.testTag("opening_retry_button")
                    ) {
                        Text("Retry")
                    }
                }
            }
        }
    }
}
