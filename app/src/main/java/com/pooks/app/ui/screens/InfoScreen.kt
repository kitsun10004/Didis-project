package com.pooks.app.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.BookmarkAdded
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.FileUpload
import androidx.compose.material.icons.outlined.Star
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.pooks.app.data.model.BookDetail
import com.pooks.app.data.model.BookEntity
import com.pooks.app.data.model.BookSource
import com.pooks.app.data.model.DiscoveryBook
import com.pooks.app.data.model.DownloadOption
import com.pooks.app.data.model.DownloadStatus
import com.pooks.app.ui.theme.BabyBlueEyes
import com.pooks.app.ui.theme.CoolCerulean
import com.pooks.app.ui.theme.MidnightBlue
import com.pooks.app.ui.theme.PooksThemeTokens
import com.pooks.app.ui.theme.blendSpineColor
import com.pooks.app.ui.theme.subtleTintFromCover
import com.pooks.app.util.BookUtils
import java.io.File

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun InfoScreen(
    detail: BookDetail,
    libraryBook: BookEntity?,
    selectedOption: DownloadOption?,
    actionMessage: String?,
    onBack: () -> Unit,
    onAddToLibrary: () -> Unit,
    onSelectDownloadOption: (DownloadOption) -> Unit,
    onDownloadClick: () -> Unit,
    onCancelDownload: () -> Unit,
    onReadClick: () -> Unit,
    onReadOnline: () -> Unit,
    onImportOwnFile: () -> Unit,
    onOpenRelatedBook: (DiscoveryBook) -> Unit,
    onMessageShown: () -> Unit
) {
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }
    var expandDescription by remember { mutableStateOf(false) }

    val isNight = PooksThemeTokens.extended.isNight
    val bgTint = subtleTintFromCover(
        coverColorInt = libraryBook?.dominantColor ?: detail.dominantColor,
        fallback = MaterialTheme.colorScheme.background
    )

    val onShelf = libraryBook?.onShelf == true
    val isDownloaded = libraryBook?.isDownloaded == true
    val dlStatus = libraryBook?.dlStatus ?: DownloadStatus.NONE
    val coverModel: Any? = (libraryBook?.localCoverPath ?: detail.localCoverPath)
        ?.let { File(it) }?.takeIf { it.exists() }
        ?: detail.coverUrl

    LaunchedEffect(actionMessage) {
        if (actionMessage != null) {
            snackbarHostState.showSnackbar(actionMessage)
            onMessageShown()
        }
    }

    Scaffold(
        containerColor = bgTint,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        bottomBar = {
            Surface(
                color = MaterialTheme.colorScheme.surfaceVariant,
                tonalElevation = 4.dp,
                shadowElevation = 8.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (dlStatus == DownloadStatus.DOWNLOADING || dlStatus == DownloadStatus.QUEUED) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            LinearProgressIndicator(
                                progress = { ((libraryBook?.downloadProgress ?: 0) / 100f).coerceIn(0f, 1f) },
                                modifier = Modifier.weight(1f).height(6.dp).clip(RoundedCornerShape(3.dp)),
                                color = CoolCerulean
                            )
                            Text(
                                text = "${libraryBook?.downloadProgress ?: 0}%",
                                style = MaterialTheme.typography.labelSmall
                            )
                            IconButton(onClick = onCancelDownload) {
                                Icon(Icons.Outlined.Close, contentDescription = "Cancel download")
                            }
                        }
                    }

                    if (detail.source == BookSource.GUTENBERG && detail.id.startsWith("pg_")) {
                        OutlinedButton(
                            onClick = onReadOnline,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(46.dp)
                                .testTag("info_read_online_button")
                        ) {
                            Text("Read online")
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        OutlinedButton(
                            onClick = onAddToLibrary,
                            enabled = !onShelf,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("info_add_to_library_button")
                        ) {
                            if (onShelf) {
                                Icon(
                                    Icons.Outlined.BookmarkAdded,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text("On your shelf", maxLines = 1)
                            } else {
                                Text("Add to library", maxLines = 1)
                            }
                        }

                        when {
                            isDownloaded -> Button(
                                onClick = onReadClick,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("info_read_button")
                            ) {
                                Text("Read")
                            }
                            detail.downloadOptions.isNotEmpty() -> Button(
                                onClick = onDownloadClick,
                                enabled = dlStatus != DownloadStatus.DOWNLOADING && dlStatus != DownloadStatus.QUEUED,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("info_download_button")
                            ) {
                                Icon(Icons.Outlined.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(if (dlStatus == DownloadStatus.FAILED) "Retry" else "Download")
                            }
                            else -> Button(
                                onClick = onImportOwnFile,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("info_import_own_button")
                            ) {
                                Icon(Icons.Outlined.FileUpload, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Import file", maxLines = 1)
                            }
                        }
                    }
                    val gutenbergId = detail.id.removePrefix("pg_").toIntOrNull()
                        .takeIf { detail.source == BookSource.GUTENBERG }
                    if (gutenbergId != null) {
                        TextButton(
                            onClick = {
                                val onlineUrl = "https://www.gutenberg.org/ebooks/$gutenbergId"
                                runCatching {
                                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(onlineUrl)))
                                }
                            },
                            modifier = Modifier.fillMaxWidth().height(40.dp)
                        ) {
                            Text("Read online")
                            Spacer(Modifier.width(4.dp))
                            Icon(
                                Icons.AutoMirrored.Outlined.OpenInNew,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            }
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .statusBarsPadding(),
            contentPadding = PaddingValues(bottom = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("info_back_button")
                    ) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back")
                    }
                    Spacer(Modifier.weight(1f))
                    val openLibraryUrl = detail.openLibraryKey?.takeIf { it.isNotBlank() }?.let { key ->
                        if (key.startsWith("https://")) key else "https://openlibrary.org$key"
                    }
                    if (detail.source == BookSource.OPEN_LIBRARY && openLibraryUrl != null) {
                        TextButton(
                            onClick = {
                                runCatching {
                                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(openLibraryUrl)))
                                }
                            }
                        ) {
                            Text("Open Library", style = MaterialTheme.typography.labelSmall)
                            Spacer(Modifier.width(4.dp))
                            Icon(Icons.AutoMirrored.Outlined.OpenInNew, contentDescription = null, modifier = Modifier.size(14.dp))
                        }
                    }
                }
            }

            item {
                Box(
                    modifier = Modifier
                        .width(188.dp)
                        .height(276.dp)
                        .shadow(14.dp, RoundedCornerShape(12.dp))
                        .clip(RoundedCornerShape(12.dp))
                        .background(blendSpineColor(libraryBook?.dominantColor ?: detail.dominantColor, isNight)),
                    contentAlignment = Alignment.Center
                ) {
                    if (coverModel != null) {
                        AsyncImage(
                            model = coverModel,
                            contentDescription = detail.title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Text(
                            text = detail.title,
                            style = MaterialTheme.typography.headlineSmall,
                            color = MaterialTheme.colorScheme.onPrimary,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                }
            }

            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp, vertical = 20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = detail.title,
                        style = MaterialTheme.typography.headlineLarge,
                        color = MaterialTheme.colorScheme.onBackground,
                        textAlign = TextAlign.Center
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = detail.author,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.78f),
                        textAlign = TextAlign.Center
                    )

                    // Metadata row — hides any missing fields gracefully
                    val metaParts = buildList {
                        detail.publishedYear?.takeIf { it.isNotBlank() }?.let { add(it) }
                        detail.pageCount?.takeIf { it > 0 }?.let { add("$it pages") }
                        detail.language?.takeIf { it.isNotBlank() }?.let { add(it.uppercase()) }
                    }
                    if (metaParts.isNotEmpty() || detail.rating != null) {
                        Spacer(Modifier.height(10.dp))
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (metaParts.isNotEmpty()) {
                                Text(
                                    text = metaParts.joinToString("  ·  "),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.7f)
                                )
                            }
                            detail.rating?.takeIf { it > 0f }?.let { r ->
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        Icons.Outlined.Star,
                                        contentDescription = "Rating",
                                        modifier = Modifier.size(14.dp),
                                        tint = MaterialTheme.colorScheme.onBackground
                                    )
                                    Spacer(Modifier.width(2.dp))
                                    Text(
                                        text = String.format("%.1f", r),
                                        style = MaterialTheme.typography.bodySmall,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                        }
                    }

                    // Genre chips
                    if (detail.categories.isNotEmpty()) {
                        Spacer(Modifier.height(12.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            detail.categories.take(5).forEach { cat ->
                                Surface(
                                    color = MaterialTheme.colorScheme.surfaceVariant,
                                    shape = RoundedCornerShape(8.dp)
                                ) {
                                    Text(
                                        text = cat,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                    )
                                }
                            }
                        }
                    }

                    // Format & source selection or "No free download" fallback
                    Spacer(Modifier.height(18.dp))
                    if (detail.downloadOptions.isNotEmpty()) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalAlignment = Alignment.Start
                        ) {
                            Text(
                                text = "Available free copies",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.72f)
                            )
                            Spacer(Modifier.height(6.dp))
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                detail.downloadOptions.forEach { opt ->
                                    val selected = opt.id == (selectedOption?.id ?: detail.downloadOptions.firstOrNull()?.id)
                                    FilterChip(
                                        selected = selected,
                                        onClick = { onSelectDownloadOption(opt) },
                                        label = { Text("${opt.format.name} · ${opt.source.displayName}") },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = if (isNight) CoolCerulean else BabyBlueEyes,
                                            selectedLabelColor = MidnightBlue
                                        )
                                    )
                                }
                            }
                        }
                    } else if (!isDownloaded) {
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "No free download",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Medium
                                )
                                TextButton(onClick = onImportOwnFile) {
                                    Text("Import my own file")
                                }
                            }
                        }
                    }

                    if (!detail.description.isNullOrBlank()) {
                        Spacer(Modifier.height(18.dp))
                        val cleanDescription = remember(detail.description) {
                            BookUtils.stripHtml(detail.description)
                        }
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .animateContentSize()
                        ) {
                            Text(
                                text = cleanDescription,
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onBackground,
                                maxLines = if (expandDescription) Int.MAX_VALUE else 5,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (cleanDescription.length > 220) {
                                TextButton(
                                    onClick = { expandDescription = !expandDescription },
                                    contentPadding = PaddingValues(horizontal = 0.dp, vertical = 4.dp)
                                ) {
                                    Text(if (expandDescription) "Show less" else "Read more")
                                }
                            }
                        }
                    }

                    if (detail.source == BookSource.OPEN_LIBRARY) {
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = "Metadata from Open Library",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.65f)
                        )
                    }
                }
            }

            if (detail.moreByAuthor.isNotEmpty()) {
                item {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 8.dp)
                    ) {
                        Text(
                            text = "More by this author",
                            style = MaterialTheme.typography.headlineSmall,
                            color = MaterialTheme.colorScheme.onBackground,
                            modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp)
                        )
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 24.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            items(detail.moreByAuthor, key = { it.id }) { related ->
                                Column(
                                    modifier = Modifier
                                        .width(100.dp)
                                        .clickable { onOpenRelatedBook(related) }
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .aspectRatio(0.68f)
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(MaterialTheme.colorScheme.surfaceVariant)
                                    ) {
                                        if (related.coverUrl != null) {
                                            AsyncImage(
                                                model = related.coverUrl,
                                                contentDescription = related.title,
                                                contentScale = ContentScale.Crop,
                                                modifier = Modifier.fillMaxSize()
                                            )
                                        }
                                    }
                                    Spacer(Modifier.height(4.dp))
                                    Text(
                                        text = related.title,
                                        style = MaterialTheme.typography.labelSmall,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
