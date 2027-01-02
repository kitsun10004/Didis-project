package com.pooks.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Sort
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import coil.imageLoader
import coil.request.ImageRequest
import coil.request.SuccessResult
import com.pooks.app.data.model.BookEntity
import com.pooks.app.data.model.SortOrder
import com.pooks.app.ui.components.BookOpeningOrigin
import com.pooks.app.ui.components.BookSpineItem
import com.pooks.app.ui.components.ContinueReadingCard
import com.pooks.app.ui.theme.PooksThemeTokens
import com.pooks.app.util.BookUtils

@Composable
fun BookshelfScreen(
    books: List<BookEntity>,
    continueReadingBook: BookEntity?,
    sortOrder: SortOrder,
    isReorderMode: Boolean,
    recentlyRemovedId: String?,
    newlyAddedBookId: String?,
    onAddClick: () -> Unit,
    onSearchClick: () -> Unit,
    onSettingsClick: () -> Unit,
    onSortSelected: (SortOrder) -> Unit,
    onToggleReorderMode: (Boolean) -> Unit,
    onMoveBook: (from: Int, to: Int) -> Unit,
    onBookTap: (BookOpeningOrigin) -> Unit,
    onContinueReadingTap: (BookEntity) -> Unit,
    onRemoveBook: (String) -> Unit,
    onUndoRemove: (String) -> Unit,
    onClearRecentlyRemoved: () -> Unit,
    onDeleteFile: (String) -> Unit,
    onDominantColorExtracted: (bookId: String, colorInt: Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val snackbarHostState = remember { SnackbarHostState() }
    var showSortMenu by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val extended = PooksThemeTokens.extended

    // Extract dominant cover color via Palette API for any cover URL that doesn't have one yet
    LaunchedEffect(books) {
        books.filter { it.dominantColor == null && !it.coverUrl.isNullOrBlank() }.take(8).forEach { book ->
            runCatching {
                val req = ImageRequest.Builder(context)
                    .data(book.coverUrl)
                    .allowHardware(false)
                    .size(128)
                    .build()
                val result = context.imageLoader.execute(req)
                if (result is SuccessResult) {
                    val bitmap = (result.drawable as? android.graphics.drawable.BitmapDrawable)?.bitmap
                    if (bitmap != null) {
                        val color = BookUtils.extractDominantColor(bitmap)
                        if (color != null) onDominantColorExtracted(book.id, color)
                    }
                }
            }
        }
    }

    LaunchedEffect(recentlyRemovedId) {
        val removedId = recentlyRemovedId ?: return@LaunchedEffect
        val res = snackbarHostState.showSnackbar(
            message = "Removed from shelf",
            actionLabel = "Undo",
            duration = SnackbarDuration.Short
        )
        if (res == SnackbarResult.ActionPerformed) {
            onUndoRemove(removedId)
        } else {
            onClearRecentlyRemoved()
        }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        floatingActionButton = {
            FloatingActionButton(
                onClick = onAddClick,
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                shape = CircleShape,
                modifier = Modifier
                    .navigationBarsPadding()
                    .testTag("add_book_fab")
            ) {
                Icon(
                    imageVector = Icons.Outlined.Add,
                    contentDescription = "Add a book",
                    modifier = Modifier.size(26.dp)
                )
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .statusBarsPadding(),
            contentAlignment = Alignment.TopCenter
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 840.dp)
            ) {
            // Top bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 20.dp, end = 8.dp, top = 8.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Pooks",
                    style = MaterialTheme.typography.displaySmall,
                    color = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.weight(1f)
                )
                Box {
                    IconButton(
                        onClick = { showSortMenu = true },
                        modifier = Modifier.testTag("shelf_sort_button")
                    ) {
                        Icon(Icons.AutoMirrored.Outlined.Sort, contentDescription = "Sort shelf")
                    }
                    DropdownMenu(expanded = showSortMenu, onDismissRequest = { showSortMenu = false }) {
                        SortOrder.entries.forEach { order ->
                            DropdownMenuItem(
                                text = { Text(order.displayName) },
                                trailingIcon = if (order == sortOrder) {
                                    { Icon(Icons.Outlined.Check, contentDescription = null) }
                                } else null,
                                onClick = {
                                    showSortMenu = false
                                    onSortSelected(order)
                                }
                            )
                        }
                    }
                }
                IconButton(
                    onClick = onSearchClick,
                    modifier = Modifier.testTag("shelf_search_button")
                ) {
                    Icon(Icons.Outlined.Search, contentDescription = "Search books")
                }
                IconButton(
                    onClick = onSettingsClick,
                    modifier = Modifier.testTag("shelf_settings_button")
                ) {
                    Icon(Icons.Outlined.Settings, contentDescription = "Settings")
                }
            }

            if (isReorderMode) {
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(start = 16.dp, end = 8.dp, top = 4.dp, bottom = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Long-press a cover to move it left or right",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(onClick = { onToggleReorderMode(false) }) {
                            Text("Done")
                        }
                    }
                }
            }

            // Continue reading card
            if (continueReadingBook != null) {
                ContinueReadingCard(
                    book = continueReadingBook,
                    onClick = { onContinueReadingTap(continueReadingBook) },
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                )
            }

            Spacer(Modifier.height(8.dp))

            if (books.isEmpty()) {
                // Calm empty shelf
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 24.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = "Tap + to add your first book",
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.78f),
                        textAlign = TextAlign.Center
                    )
                    Spacer(Modifier.height(24.dp))
                    ShelfPlank(extended.shelfColor, extended.shelfHighlight, extended.shelfShadow)
                }
            } else {
                BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                    val availableDp = (maxWidth - 32.dp).coerceAtLeast(240.dp)
                    val booksPerShelf = ((availableDp.value / 116f).toInt()).coerceIn(1, 12)
                    val rows = remember(books, booksPerShelf) { books.chunked(booksPerShelf) }

                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(top = 8.dp, bottom = 96.dp),
                        verticalArrangement = Arrangement.spacedBy(24.dp)
                    ) {
                        itemsIndexed(rows) { rowIndex, rowBooks ->
                            Column(modifier = Modifier.fillMaxWidth()) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 18.dp),
                                    horizontalArrangement = Arrangement.Start,
                                    verticalAlignment = Alignment.Bottom
                                ) {
                                    rowBooks.forEachIndexed { colIndex, book ->
                                        val globalIndex = rowIndex * booksPerShelf + colIndex
                                        val openFromRect: (Rect) -> Unit = { rect ->
                                            onBookTap(
                                                BookOpeningOrigin(
                                                    bookId = book.id,
                                                    title = book.title,
                                                    author = book.author,
                                                    coverUrl = book.coverUrl,
                                                    localCoverPath = book.localCoverPath,
                                                    dominantColor = book.dominantColor,
                                                    originBounds = rect,
                                                    fromSpine = true
                                                )
                                            )
                                        }
                                        BookSpineItem(
                                            book = book,
                                            isReorderMode = isReorderMode,
                                            isNewlyAdded = book.id == newlyAddedBookId,
                                            onTap = openFromRect,
                                            onViewInfo = openFromRect,
                                            onMoveStart = { onToggleReorderMode(!isReorderMode) },
                                            onMoveLeft = { onMoveBook(globalIndex, (globalIndex - 1).coerceAtLeast(0)) },
                                            onMoveRight = { onMoveBook(globalIndex, (globalIndex + 1).coerceAtMost(books.lastIndex)) },
                                            onRemove = { onRemoveBook(book.id) },
                                            onDeleteFile = { onDeleteFile(book.id) }
                                        )
                                    }
                                }
                                ShelfPlank(extended.shelfColor, extended.shelfHighlight, extended.shelfShadow)
                            }
                        }
                    }
                }
            }
            }
        }
    }
}

@Composable
private fun ShelfPlank(
    shelfColor: androidx.compose.ui.graphics.Color,
    highlight: androidx.compose.ui.graphics.Color,
    shadowColor: androidx.compose.ui.graphics.Color
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp)
            .height(16.dp)
            .shadow(6.dp, RoundedCornerShape(4.dp), ambientColor = shadowColor)
            .background(
                Brush.verticalGradient(
                    colors = listOf(highlight, shelfColor, shadowColor.copy(alpha = 0.85f))
                ),
                shape = RoundedCornerShape(4.dp)
            )
    )
}
