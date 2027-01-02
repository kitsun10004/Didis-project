package com.pooks.app.reader

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.pooks.app.data.local.SettingsDataStore
import com.pooks.app.data.model.BookEntity
import com.pooks.app.data.model.BookmarkEntity
import com.pooks.app.data.model.HighlightEntity
import com.pooks.app.data.model.ReaderSettings
import com.pooks.app.data.repository.AuthRepository
import com.pooks.app.data.repository.LibraryRepository
import com.pooks.app.data.repository.SyncRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import org.readium.r2.shared.publication.Link
import org.readium.r2.shared.publication.Locator
import org.readium.r2.shared.publication.Publication
import org.readium.r2.shared.publication.services.content.content
import org.readium.r2.shared.publication.services.search.search
import java.io.File
import java.util.UUID

sealed class ReaderLoadState {
    data object Loading : ReaderLoadState()
    data class Ready(
        val book: BookEntity,
        val publication: Publication,
        val initialLocator: Locator?,
        val toc: List<Link>
    ) : ReaderLoadState()
    data class Error(val message: String) : ReaderLoadState()
}

class ReaderViewModel(
    private val bookId: String,
    private val readiumEngine: ReadiumEngine,
    private val libraryRepository: LibraryRepository,
    private val settingsDataStore: SettingsDataStore,
    private val authRepository: AuthRepository,
    private val syncRepository: SyncRepository
) : ViewModel() {

    private val _loadState = MutableStateFlow<ReaderLoadState>(ReaderLoadState.Loading)
    val loadState: StateFlow<ReaderLoadState> = _loadState.asStateFlow()

    val readerSettings: StateFlow<ReaderSettings> = settingsDataStore.preferences
        .map { it.readerSettings }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), ReaderSettings())

    val bookmarks: StateFlow<List<BookmarkEntity>> = libraryRepository.observeBookmarks(bookId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val highlights: StateFlow<List<HighlightEntity>> = libraryRepository.observeHighlights(bookId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _currentLocator = MutableStateFlow<Locator?>(null)
    val currentLocator: StateFlow<Locator?> = _currentLocator.asStateFlow()

    private val _currentProgress = MutableStateFlow(0f)
    val currentProgress: StateFlow<Float> = _currentProgress.asStateFlow()

    private val _searchResults = MutableStateFlow<List<Locator>>(emptyList())
    val searchResults: StateFlow<List<Locator>> = _searchResults.asStateFlow()

    private val _isSearching = MutableStateFlow(false)
    val isSearching: StateFlow<Boolean> = _isSearching.asStateFlow()

    init {
        openBook()
    }

    fun openBook() {
        viewModelScope.launch {
            _loadState.value = ReaderLoadState.Loading
            try {
                val book = libraryRepository.getBookById(bookId)
                    ?: run {
                        _loadState.value = ReaderLoadState.Error("This book could not be found in your library.")
                        return@launch
                    }
                val filePath = book.localFilePath
                if (filePath.isNullOrBlank()) {
                    _loadState.value = ReaderLoadState.Error("This book isn't downloaded yet.")
                    return@launch
                }
                val file = File(filePath)
                when (val res = withTimeout(60_000L) {
                    readiumEngine.openPublication(book.id, file)
                }) {
                    is PublicationOpenResult.Success -> {
                        val pub = res.publication
                        val savedLocator = book.lastLocatorJson?.let { json ->
                            runCatching { Locator.fromJSON(org.json.JSONObject(json)) }.getOrNull()
                        }
                        _currentLocator.value = savedLocator
                        _currentProgress.value = book.progressPercent
                        libraryRepository.markOpened(book.id)
                        _loadState.value = ReaderLoadState.Ready(
                            book = book,
                            publication = pub,
                            initialLocator = savedLocator,
                            toc = flattenToc(pub.tableOfContents)
                        )
                    }
                    is PublicationOpenResult.Failure -> {
                        _loadState.value = ReaderLoadState.Error(res.userMessage)
                    }
                }
            } catch (_: TimeoutCancellationException) {
                _loadState.value = ReaderLoadState.Error(
                    "Opening this book took too long. Check the file and try again."
                )
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                _loadState.value = ReaderLoadState.Error(
                    error.localizedMessage ?: "Pooks couldn't open this book. Try importing it again."
                )
            }
        }
    }

    fun onLocatorChanged(locator: Locator) {
        _currentLocator.value = locator
        val total = locator.locations.totalProgression
        val pct = if (total != null) (total * 100.0).toFloat().coerceIn(0f, 100f) else _currentProgress.value
        _currentProgress.value = pct
        viewModelScope.launch {
            libraryRepository.updateReadingProgress(
                bookId = bookId,
                progress = pct,
                locatorJson = locator.toJSON().toString()
            )
        }
    }

    fun addBookmark(label: String? = null) {
        val loc = _currentLocator.value ?: return
        val title = label?.takeIf { it.isNotBlank() }
            ?: loc.title?.takeIf { it.isNotBlank() }
            ?: "Bookmark at ${_currentProgress.value.toInt()}%"
        viewModelScope.launch {
            libraryRepository.upsertBookmark(
                BookmarkEntity(
                    id = "bm_${UUID.randomUUID().toString().take(12)}",
                    bookId = bookId,
                    title = title,
                    locatorJson = loc.toJSON().toString(),
                    progressPercent = _currentProgress.value
                )
            )
        }
    }

    fun deleteBookmark(id: String) {
        viewModelScope.launch { libraryRepository.deleteBookmark(id) }
    }

    fun addHighlight(selectedText: String, note: String? = null) {
        val loc = _currentLocator.value ?: return
        if (selectedText.isBlank()) return
        viewModelScope.launch {
            libraryRepository.upsertHighlight(
                HighlightEntity(
                    id = "hl_${UUID.randomUUID().toString().take(12)}",
                    bookId = bookId,
                    locatorJson = loc.toJSON().toString(),
                    selectedText = selectedText.trim(),
                    note = note?.trim()?.takeIf { it.isNotEmpty() }
                )
            )
        }
    }

    fun deleteHighlight(id: String) {
        viewModelScope.launch { libraryRepository.deleteHighlight(id) }
    }

    fun updateSettings(transform: (ReaderSettings) -> ReaderSettings) {
        viewModelScope.launch { settingsDataStore.updateReaderSettings(transform) }
    }

    fun searchInBook(query: String) {
        val ready = _loadState.value as? ReaderLoadState.Ready ?: return
        val clean = query.trim()
        if (clean.isEmpty()) {
            _searchResults.value = emptyList()
            return
        }
        viewModelScope.launch {
            _isSearching.value = true
            val found = mutableListOf<Locator>()
            try {
                val iterator = ready.publication.search(clean)
                if (iterator != null) {
                    var count = 0
                    while (count < 40) {
                        val page = iterator.next().getOrNull() ?: break
                        if (page.locators.isEmpty()) break
                        found.addAll(page.locators)
                        count += page.locators.size
                    }
                    iterator.close()
                }
            } catch (_: Exception) {
                // Gracefully show whatever results were gathered
            }
            _searchResults.value = found
            _isSearching.value = false
        }
    }

    suspend fun extractReadableTextFromCurrentSection(): String {
        val ready = _loadState.value as? ReaderLoadState.Ready ?: return ""
        val locator = _currentLocator.value
        val builder = StringBuilder()
        runCatching {
            val content = ready.publication.content(locator) ?: return ""
            val iterator = content.iterator()
            var steps = 0
            while (steps < 28 && iterator.hasNext()) {
                val el = iterator.next()
                val text = (el as? org.readium.r2.shared.publication.services.content.Content.TextElement)
                    ?.segments?.joinToString(" ") { it.text }
                if (!text.isNullOrBlank()) {
                    builder.append(text).append(' ')
                }
                steps++
            }
        }
        return builder.toString()
    }

    fun syncOnExit() {
        viewModelScope.launch {
            if (authRepository.currentUser.value != null) {
                libraryRepository.getBookById(bookId)?.let { syncRepository.pushBookMetadata(it) }
            }
        }
    }

    private fun flattenToc(links: List<Link>, depth: Int = 0): List<Link> {
        val out = mutableListOf<Link>()
        links.forEach { link ->
            val title = if (depth > 0) "${"  ".repeat(depth)}${link.title ?: "Chapter"}" else link.title ?: "Chapter"
            out.add(link.copy(title = title))
            if (link.children.isNotEmpty()) {
                out.addAll(flattenToc(link.children, depth + 1))
            }
        }
        return out
    }

    override fun onCleared() {
        super.onCleared()
        // Keep publication cache managed by ReadiumEngine; close only if desired
    }
}
