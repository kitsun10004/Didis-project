package com.pooks.app.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CloudDone
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.DragIndicator
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.RemoveCircleOutline
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pooks.app.data.model.BookEntity
import com.pooks.app.ui.theme.CoolCerulean
import com.pooks.app.ui.theme.CormorantGaramond
import com.pooks.app.ui.theme.InterFont
import com.pooks.app.ui.theme.PooksThemeTokens
import com.pooks.app.ui.theme.accessibleTextOn
import com.pooks.app.ui.theme.blendSpineColor
import kotlin.math.abs

fun spineWidthForBook(pageCount: Int?): Dp {
    val pages = (pageCount ?: 260).coerceIn(80, 900)
    val t = (pages - 80f) / (900f - 80f)
    return (48f + t * 16f).dp // 48–64 dp scaled by page count
}

fun spineHeightForBook(bookId: String): Dp {
    val hash = abs(bookId.hashCode()) % 4
    return when (hash) {
        0 -> 196.dp
        1 -> 212.dp
        2 -> 204.dp
        else -> 222.dp
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun BookSpineItem(
    book: BookEntity,
    isReorderMode: Boolean,
    isNewlyAdded: Boolean,
    onTap: (Rect) -> Unit,
    onViewInfo: (Rect) -> Unit,
    onMoveStart: () -> Unit,
    onMoveLeft: () -> Unit,
    onMoveRight: () -> Unit,
    onRemove: () -> Unit,
    onDeleteFile: () -> Unit,
    modifier: Modifier = Modifier
) {
    val haptics = LocalHapticFeedback.current
    val isNight = PooksThemeTokens.extended.isNight
    val reduceMotion = PooksThemeTokens.extended.reduceMotion

    var bounds by remember { mutableStateOf(Rect.Zero) }
    var showMenu by remember { mutableStateOf(false) }

    val width = remember(book.pageCount) { spineWidthForBook(book.pageCount) }
    val height = remember(book.id) { spineHeightForBook(book.id) }
    val spineColor = remember(book.dominantColor, isNight) {
        blendSpineColor(book.dominantColor, isNight)
    }
    val textColor = remember(spineColor) { accessibleTextOn(spineColor) }

    // Drop-in spring animation for newly added books
    val dropOffsetY = remember(book.id) { Animatable(if (isNewlyAdded && !reduceMotion) -88f else 0f) }
    LaunchedEffect(isNewlyAdded) {
        if (isNewlyAdded && !reduceMotion) {
            dropOffsetY.animateTo(
                targetValue = 0f,
                animationSpec = spring(
                    dampingRatio = 0.56f,
                    stiffness = Spring.StiffnessMediumLow
                )
            )
        } else {
            dropOffsetY.snapTo(0f)
        }
    }

    val pctRead = book.progressPercent.toInt().coerceIn(0, 100)
    val a11yDesc = "${book.title} by ${book.author}, $pctRead% read" +
        if (book.isDownloaded) ", downloaded for offline reading" else ""

    Box(
        modifier = modifier
            .graphicsLayer { translationY = dropOffsetY.value }
            .onGloballyPositioned { coords -> bounds = coords.boundsInRoot() }
            .width(width)
            .height(height)
            .padding(horizontal = 2.dp)
            .testTag("spine_${book.id}")
            .semantics { contentDescription = a11yDesc }
    ) {
        // Tactile rounded spine body with subtle edge highlights
        Box(
            modifier = Modifier
                .fillMaxSize()
                .shadow(
                    elevation = 4.dp,
                    shape = RoundedCornerShape(topStart = 5.dp, topEnd = 5.dp, bottomStart = 2.dp, bottomEnd = 2.dp),
                    ambientColor = Color.Black.copy(alpha = 0.25f)
                )
                .clip(RoundedCornerShape(topStart = 5.dp, topEnd = 5.dp, bottomStart = 2.dp, bottomEnd = 2.dp))
                .background(
                    Brush.horizontalGradient(
                        colors = listOf(
                            spineColor.copy(alpha = 0.90f),
                            spineColor,
                            spineColor.copy(alpha = 0.85f)
                        )
                    )
                )
                .combinedClickable(
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onTap(bounds)
                    },
                    onLongClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        showMenu = true
                    }
                )
        ) {
            // Subtle bookbinding ridges top & bottom
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 12.dp)
                    .width(width - 8.dp)
                    .height(1.dp)
                    .background(textColor.copy(alpha = 0.22f))
            )
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 14.dp)
                    .width(width - 8.dp)
                    .height(1.dp)
                    .background(textColor.copy(alpha = 0.22f))
            )

            // Progress bookmark ribbon along top right edge of spine
            if (pctRead > 0) {
                val ribbonHeight = (16f + (pctRead / 100f) * 44f).dp
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(end = 6.dp)
                        .width(6.dp)
                        .height(ribbonHeight)
                        .clip(RoundedCornerShape(bottomStart = 2.dp, bottomEnd = 2.dp))
                        .background(CoolCerulean)
                )
            }

            // Offline indicator dot
            if (book.isDownloaded) {
                Icon(
                    imageVector = Icons.Outlined.CloudDone,
                    contentDescription = null,
                    tint = textColor.copy(alpha = 0.55f),
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 4.dp)
                        .width(10.dp)
                        .height(10.dp)
                )
            }

            // Rotated title & author centered along the spine
            Column(
                modifier = Modifier
                    .align(Alignment.Center)
                    .graphicsLayer {
                        rotationZ = -90f
                        transformOrigin = TransformOrigin.Center
                    }
                    .width(height - 44.dp)
                    .padding(horizontal = 4.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = book.title,
                    fontFamily = CormorantGaramond,
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp,
                    color = textColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = book.author,
                    fontFamily = InterFont,
                    fontWeight = FontWeight.Normal,
                    fontSize = 9.sp,
                    color = textColor.copy(alpha = 0.78f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        // Long-press context menu
        DropdownMenu(
            expanded = showMenu,
            onDismissRequest = { showMenu = false }
        ) {
            DropdownMenuItem(
                text = { Text("View Info") },
                leadingIcon = { Icon(Icons.Outlined.Info, contentDescription = null) },
                onClick = {
                    showMenu = false
                    onViewInfo(bounds)
                }
            )
            DropdownMenuItem(
                text = { Text(if (isReorderMode) "Done moving" else "Move on shelf") },
                leadingIcon = { Icon(Icons.Outlined.DragIndicator, contentDescription = null) },
                onClick = {
                    showMenu = false
                    onMoveStart()
                }
            )
            if (isReorderMode) {
                DropdownMenuItem(
                    text = { Text("Move left") },
                    onClick = {
                        showMenu = false
                        onMoveLeft()
                    }
                )
                DropdownMenuItem(
                    text = { Text("Move right") },
                    onClick = {
                        showMenu = false
                        onMoveRight()
                    }
                )
            }
            DropdownMenuItem(
                text = { Text("Remove from shelf") },
                leadingIcon = { Icon(Icons.Outlined.RemoveCircleOutline, contentDescription = null) },
                onClick = {
                    showMenu = false
                    onRemove()
                }
            )
            if (book.isDownloaded) {
                DropdownMenuItem(
                    text = {
                        Text(
                            "Delete downloaded file",
                            color = MaterialTheme.colorScheme.error
                        )
                    },
                    leadingIcon = {
                        Icon(
                            Icons.Outlined.DeleteOutline,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error
                        )
                    },
                    onClick = {
                        showMenu = false
                        onDeleteFile()
                    }
                )
            }
        }
    }
}
