package com.pooks.app.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.pooks.app.data.model.BookEntity
import com.pooks.app.ui.theme.PooksThemeTokens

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
    val reduceMotion = PooksThemeTokens.extended.reduceMotion
    var bounds by remember { mutableStateOf(Rect.Zero) }
    var showMenu by remember { mutableStateOf(false) }
    val dropOffsetY = remember(book.id) { Animatable(if (isNewlyAdded && !reduceMotion) -72f else 0f) }

    LaunchedEffect(isNewlyAdded) {
        if (isNewlyAdded && !reduceMotion) {
            dropOffsetY.animateTo(0f, spring(dampingRatio = 0.58f, stiffness = Spring.StiffnessMediumLow))
        } else {
            dropOffsetY.snapTo(0f)
        }
    }

    val pctRead = book.progressPercent.toInt().coerceIn(0, 100)
    val coverShape = RoundedCornerShape(9.dp)
    val coverModel: Any? = book.localCoverPath?.takeIf { it.isNotBlank() }?.let { java.io.File(it) }
        ?.takeIf { it.exists() } ?: book.coverUrl

    Box(
        modifier = modifier
            .graphicsLayer { translationY = dropOffsetY.value }
            .onGloballyPositioned { bounds = it.boundsInRoot() }
            .width(112.dp)
            .height(164.dp)
            .padding(horizontal = 2.dp)
            .testTag("spine_${book.id}")
            .semantics {
                contentDescription = "${book.title} by ${book.author}, $pctRead% read" +
                    if (book.isDownloaded) ", downloaded for offline reading" else ""
            }
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .shadow(4.dp, coverShape, ambientColor = Color.Black.copy(alpha = 0.24f))
                .clip(coverShape)
                .background(MaterialTheme.colorScheme.surfaceVariant)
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
            if (coverModel != null) {
                AsyncImage(
                    model = coverModel,
                    contentDescription = book.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Box(
                    modifier = Modifier.fillMaxSize().background(
                        MaterialTheme.colorScheme.primaryContainer
                    ),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = book.title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center,
                        maxLines = 5,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(10.dp)
                    )
                }
            }

            if (pctRead > 0) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .fillMaxWidth(pctRead / 100f)
                        .height(3.dp)
                        .background(MaterialTheme.colorScheme.primary)
                )
            }
            if (book.isDownloaded) {
                Icon(
                    imageVector = Icons.Outlined.CloudDone,
                    contentDescription = "Downloaded",
                    tint = Color.White,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(6.dp)
                        .background(Color.Black.copy(alpha = 0.48f), RoundedCornerShape(20.dp))
                        .padding(3.dp)
                )
            }
        }

        DropdownMenu(expanded = showMenu, onDismissRequest = { showMenu = false }) {
            DropdownMenuItem(
                text = { Text("View Info") },
                leadingIcon = { Icon(Icons.Outlined.Info, contentDescription = null) },
                onClick = { showMenu = false; onViewInfo(bounds) }
            )
            DropdownMenuItem(
                text = { Text(if (isReorderMode) "Done moving" else "Move on shelf") },
                leadingIcon = { Icon(Icons.Outlined.DragIndicator, contentDescription = null) },
                onClick = { showMenu = false; onMoveStart() }
            )
            if (isReorderMode) {
                DropdownMenuItem(text = { Text("Move left") }, onClick = { showMenu = false; onMoveLeft() })
                DropdownMenuItem(text = { Text("Move right") }, onClick = { showMenu = false; onMoveRight() })
            }
            DropdownMenuItem(
                text = { Text("Remove from shelf") },
                leadingIcon = { Icon(Icons.Outlined.RemoveCircleOutline, contentDescription = null) },
                onClick = { showMenu = false; onRemove() }
            )
            if (book.isDownloaded) {
                DropdownMenuItem(
                    text = { Text("Delete downloaded file", color = MaterialTheme.colorScheme.error) },
                    leadingIcon = {
                        Icon(Icons.Outlined.DeleteOutline, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                    },
                    onClick = { showMenu = false; onDeleteFile() }
                )
            }
        }
    }
}
