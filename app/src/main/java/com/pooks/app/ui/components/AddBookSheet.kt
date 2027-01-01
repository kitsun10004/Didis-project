package com.pooks.app.ui.components

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.FileUpload
import androidx.compose.material.icons.outlined.PersonOutline
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.pooks.app.data.model.BookGenre
import com.pooks.app.data.model.DiscoveryBook
import com.pooks.app.ui.theme.BabyBlueEyes
import com.pooks.app.ui.theme.CoolCerulean
import com.pooks.app.ui.theme.MidnightBlue
import com.pooks.app.ui.theme.PooksThemeTokens
import com.pooks.app.ui.viewmodel.AddBookStep
import com.pooks.app.ui.viewmodel.AddBookUiState

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AddBookPanel(
    state: AddBookUiState,
    onFindBook: () -> Unit,
    onImportFile: () -> Unit,
    onSelectGenre: (BookGenre) -> Unit,
    onSkipAllGenres: () -> Unit,
    onAuthorSearchChange: (String) -> Unit,
    onSelectAuthor: (String) -> Unit,
    onSkipInGenre: () -> Unit,
    onGlobalSearchChange: (String) -> Unit,
    onGlobalSearchSubmit: () -> Unit,
    onToggleFreeOnly: (Boolean) -> Unit,
    onLoadNextPage: () -> Unit,
    onRetry: () -> Unit,
    onSelectBook: (DiscoveryBook, Rect) -> Unit,
    onBack: () -> Boolean,
    onDismiss: () -> Unit
) {
    BackHandler {
        if (!onBack()) onDismiss()
    }

    val panelHeightFraction = if (state.step == AddBookStep.CHOICE) 0.42f else 0.88f

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.36f))
            .clickable(onClick = onDismiss),
        contentAlignment = Alignment.BottomCenter
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(panelHeightFraction)
                .padding(horizontal = 8.dp)
                .padding(bottom = 8.dp)
                .navigationBarsPadding()
                .imePadding()
                .clickable(enabled = false) {},
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surfaceVariant,
            tonalElevation = 6.dp,
            shadowElevation = 12.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 16.dp, vertical = 12.dp)
            ) {
                // Header row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (state.step != AddBookStep.CHOICE) {
                        IconButton(
                            onClick = { if (!onBack()) onDismiss() },
                            modifier = Modifier.testTag("add_book_back")
                        ) {
                            Icon(
                                Icons.AutoMirrored.Outlined.ArrowBack,
                                contentDescription = "Back"
                            )
                        }
                    }
                    Text(
                        text = when {
                            state.isGlobalSearchActive -> "Search results"
                            state.step == AddBookStep.CHOICE -> "Add a book"
                            state.step == AddBookStep.GENRE -> "Choose a genre"
                            state.step == AddBookStep.AUTHOR -> state.selectedGenre?.displayName ?: "Choose an author"
                            else -> state.selectedAuthor ?: state.selectedGenre?.displayName ?: "Popular books"
                        },
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("add_book_close")
                    ) {
                        Icon(Icons.Outlined.Close, contentDescription = "Close")
                    }
                }

                // Global search available from any Find-a-Book step
                if (state.step != AddBookStep.CHOICE) {
                    OutlinedTextField(
                        value = state.globalSearchQuery,
                        onValueChange = onGlobalSearchChange,
                        placeholder = { Text("Search title, author, or ISBN") },
                        singleLine = true,
                        leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                        trailingIcon = {
                            if (state.globalSearchQuery.isNotEmpty()) {
                                IconButton(onClick = onGlobalSearchSubmit) {
                                    Icon(Icons.Outlined.Search, contentDescription = "Search")
                                }
                            }
                        },
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = { onGlobalSearchSubmit() }),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("add_book_global_search")
                    )
                    Spacer(Modifier.height(12.dp))
                }

                when (state.step) {
                    AddBookStep.CHOICE -> ChoiceContent(
                        onFindBook = onFindBook,
                        onImportFile = onImportFile
                    )

                    AddBookStep.GENRE -> GenreContent(
                        selectedGenre = state.selectedGenre,
                        onSelectGenre = onSelectGenre,
                        onSkipAllGenres = onSkipAllGenres
                    )

                    AddBookStep.AUTHOR -> AuthorContent(
                        state = state,
                        onSearchChange = onAuthorSearchChange,
                        onSelectAuthor = onSelectAuthor,
                        onSkipInGenre = onSkipInGenre,
                        onRetry = onRetry
                    )

                    AddBookStep.BOOKS -> BooksGridContent(
                        state = state,
                        onToggleFreeOnly = onToggleFreeOnly,
                        onLoadNextPage = onLoadNextPage,
                        onRetry = onRetry,
                        onSelectBook = onSelectBook
                    )
                }
            }
        }
    }
}

@Composable
private fun ChoiceContent(
    onFindBook: () -> Unit,
    onImportFile: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .clickable(onClick = onFindBook)
                .testTag("choice_find_book"),
            color = MaterialTheme.colorScheme.primary,
            shape = RoundedCornerShape(18.dp)
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 18.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.Search,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimary
                )
                Column {
                    Text(
                        text = "Find a book",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onPrimary
                    )
                    Text(
                        text = "Browse genres, authors, or search by ISBN",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.82f)
                    )
                }
            }
        }

        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .clickable(onClick = onImportFile)
                .testTag("choice_import_file"),
            color = MaterialTheme.colorScheme.surfaceContainerLowest,
            shape = RoundedCornerShape(18.dp)
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 18.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.FileUpload,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurface
                )
                Column {
                    Text(
                        text = "Import file",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Open an EPUB or PDF saved on this device",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.72f)
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun GenreContent(
    selectedGenre: BookGenre?,
    onSelectGenre: (BookGenre) -> Unit,
    onSkipAllGenres: () -> Unit
) {
    Column(modifier = Modifier.fillMaxSize()) {
        FlowRow(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            BookGenre.entries.forEach { genre ->
                val selected = genre == selectedGenre
                FilterChip(
                    selected = selected,
                    onClick = { onSelectGenre(genre) },
                    label = { Text(genre.displayName) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = if (PooksThemeTokens.extended.isNight) CoolCerulean else BabyBlueEyes,
                        selectedLabelColor = MidnightBlue
                    ),
                    modifier = Modifier.testTag("genre_${genre.name.lowercase()}")
                )
            }
        }
        TextButton(
            onClick = onSkipAllGenres,
            modifier = Modifier
                .align(Alignment.CenterHorizontally)
                .padding(vertical = 8.dp)
                .testTag("skip_popular_all_genres")
        ) {
            Text(
                text = "Skip to popular books",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

@Composable
private fun AuthorContent(
    state: AddBookUiState,
    onSearchChange: (String) -> Unit,
    onSelectAuthor: (String) -> Unit,
    onSkipInGenre: () -> Unit,
    onRetry: () -> Unit
) {
    Column(modifier = Modifier.fillMaxSize()) {
        OutlinedTextField(
            value = state.authorSearchQuery,
            onValueChange = onSearchChange,
            placeholder = { Text("Search authors in ${state.selectedGenre?.displayName.orEmpty()}") },
            singleLine = true,
            leadingIcon = { Icon(Icons.Outlined.PersonOutline, contentDescription = null) },
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("author_search_input")
        )
        Spacer(Modifier.height(10.dp))

        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            when {
                state.isLoadingAuthors -> CircularProgressIndicator(
                    modifier = Modifier.align(Alignment.Center),
                    color = CoolCerulean
                )
                state.error != null -> Column(
                    modifier = Modifier.align(Alignment.Center),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(state.error, color = MaterialTheme.colorScheme.error)
                    Spacer(Modifier.height(8.dp))
                    Button(onClick = onRetry) { Text("Retry") }
                }
                state.authors.isEmpty() -> Text(
                    text = "No authors found. Try another search or skip to popular books.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f),
                    modifier = Modifier.align(Alignment.Center).padding(16.dp)
                )
                else -> LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    contentPadding = PaddingValues(vertical = 4.dp)
                ) {
                    items(state.authors) { author ->
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { onSelectAuthor(author) },
                            color = MaterialTheme.colorScheme.surfaceContainerLowest
                        ) {
                            Text(
                                text = author,
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)
                            )
                        }
                    }
                }
            }
        }

        TextButton(
            onClick = onSkipInGenre,
            modifier = Modifier
                .align(Alignment.CenterHorizontally)
                .padding(vertical = 4.dp)
                .testTag("skip_popular_genre")
        ) {
            Text(
                text = "Skip to popular books",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

@Composable
private fun BooksGridContent(
    state: AddBookUiState,
    onToggleFreeOnly: (Boolean) -> Unit,
    onLoadNextPage: () -> Unit,
    onRetry: () -> Unit,
    onSelectBook: (DiscoveryBook, Rect) -> Unit
) {
    val gridState = rememberLazyGridState()
    val shouldLoadMore by remember {
        derivedStateOf {
            val total = gridState.layoutInfo.totalItemsCount
            val lastVisible = gridState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
            total > 0 && lastVisible >= total - 4
        }
    }

    LaunchedEffect(shouldLoadMore) {
        if (shouldLoadMore) onLoadNextPage()
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            FilterChip(
                selected = state.freeOnly,
                onClick = { onToggleFreeOnly(!state.freeOnly) },
                label = { Text("Free to download only") },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = if (PooksThemeTokens.extended.isNight) CoolCerulean else BabyBlueEyes,
                    selectedLabelColor = MidnightBlue
                ),
                modifier = Modifier.testTag("filter_free_only")
            )
            Text(
                text = "Open Library",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
            )
        }

        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            when {
                state.isLoadingBooks -> CircularProgressIndicator(
                    modifier = Modifier.align(Alignment.Center),
                    color = CoolCerulean
                )
                state.error != null && state.books.isEmpty() -> Column(
                    modifier = Modifier.align(Alignment.Center).padding(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(state.error, color = MaterialTheme.colorScheme.error)
                    Spacer(Modifier.height(10.dp))
                    Button(onClick = onRetry) { Text("Retry") }
                }
                state.books.isEmpty() -> Text(
                    text = "No matching books found. Try another search or turn off \"Free to download only\".",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.74f),
                    modifier = Modifier.align(Alignment.Center).padding(16.dp)
                )
                else -> LazyVerticalGrid(
                    state = gridState,
                    columns = GridCells.Adaptive(minSize = 112.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                    contentPadding = PaddingValues(bottom = 16.dp)
                ) {
                    items(state.books, key = { it.id }) { book ->
                        DiscoveryBookCard(
                            book = book,
                            onClick = { rect -> onSelectBook(book, rect) }
                        )
                    }
                    if (state.isLoadingMore) {
                        item(span = { GridItemSpan(maxLineSpan) }) {
                            Box(
                                modifier = Modifier.fillMaxWidth().padding(16.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(28.dp),
                                    color = CoolCerulean,
                                    strokeWidth = 2.dp
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DiscoveryBookCard(
    book: DiscoveryBook,
    onClick: (Rect) -> Unit
) {
    var bounds by remember { mutableStateOf(Rect.Zero) }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick(bounds) }
            .testTag("discovery_book_${book.id}")
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(0.68f)
                .onGloballyPositioned { coords -> bounds = coords.boundsInRoot() }
                .clip(RoundedCornerShape(10.dp))
                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
        ) {
            if (book.coverUrl != null) {
                AsyncImage(
                    model = book.coverUrl,
                    contentDescription = "${book.title} by ${book.author}",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Text(
                    text = book.title,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.align(Alignment.Center).padding(8.dp)
                )
            }
            if (book.onShelf) {
                Surface(
                    color = MaterialTheme.colorScheme.primary,
                    shape = RoundedCornerShape(6.dp),
                    modifier = Modifier.align(Alignment.TopEnd).padding(6.dp)
                ) {
                    Text(
                        text = "On your shelf",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(
            text = book.title,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = listOfNotNull(book.author.takeIf { it.isNotBlank() }, book.publishedYear).joinToString(" · "),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.72f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
