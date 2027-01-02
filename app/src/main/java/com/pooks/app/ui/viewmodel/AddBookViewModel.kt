package com.pooks.app.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.pooks.app.data.model.BookGenre
import com.pooks.app.data.model.DiscoveryBook
import com.pooks.app.data.repository.DiscoveryRepository
import com.pooks.app.data.repository.LibraryRepository
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay
import java.io.InterruptedIOException

enum class AddBookStep {
    CHOICE,
    GENRE,
    AUTHOR,
    BOOKS
}

data class AddBookUiState(
    val step: AddBookStep = AddBookStep.CHOICE,
    val selectedGenre: BookGenre? = null,
    val selectedAuthor: String? = null,
    val authorSearchQuery: String = "",
    val authors: List<String> = emptyList(),
    val isLoadingAuthors: Boolean = false,
    val globalSearchQuery: String = "",
    val isGlobalSearchActive: Boolean = false,
    val freeOnly: Boolean = false,
    val books: List<DiscoveryBook> = emptyList(),
    val isLoadingBooks: Boolean = false,
    val isLoadingMore: Boolean = false,
    val canLoadMore: Boolean = true,
    val page: Int = 0,
    val error: String? = null,
    val skippedFromStep: AddBookStep? = null
)

class AddBookViewModel(
    private val discoveryRepository: DiscoveryRepository,
    private val libraryRepository: LibraryRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(AddBookUiState())
    val uiState: StateFlow<AddBookUiState> = _uiState.asStateFlow()

    private var activeJob: Job? = null
    private var shelfIds: Set<String> = emptySet()

    init {
        viewModelScope.launch {
            libraryRepository.observeShelfBookIds().collect { ids ->
                shelfIds = ids.toSet()
                _uiState.value = _uiState.value.copy(
                    books = _uiState.value.books.map { book ->
                        book.copy(onShelf = shelfIds.contains(book.id) || (book.isbn != null && shelfIds.contains(book.isbn)))
                    }
                )
            }
        }
    }

    /**
     * Always resets to Step 1 (choice). Skip taps are strictly transient and never persisted.
     */
    fun resetOnOpen() {
        activeJob?.cancel()
        _uiState.value = AddBookUiState(step = AddBookStep.CHOICE)
    }

    fun startFindBook() {
        _uiState.value = _uiState.value.copy(
            step = AddBookStep.GENRE,
            isGlobalSearchActive = false,
            error = null
        )
    }

    fun selectGenre(genre: BookGenre) {
        _uiState.value = _uiState.value.copy(
            step = AddBookStep.AUTHOR,
            selectedGenre = genre,
            selectedAuthor = null,
            authorSearchQuery = "",
            isGlobalSearchActive = false,
            error = null
        )
        loadAuthors(genre, "")
    }

    fun updateAuthorSearch(query: String) {
        _uiState.value = _uiState.value.copy(authorSearchQuery = query)
        val genre = _uiState.value.selectedGenre ?: return
        loadAuthors(genre, query)
    }

    private fun loadAuthors(genre: BookGenre, query: String) {
        activeJob?.cancel()
        activeJob = viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isLoadingAuthors = true, error = null)
            // Collapse rapid keystrokes into one catalogue request.
            delay(250L)
            try {
                withTimeout(20_000L) {
                    discoveryRepository.getAuthorsForGenre(genre, query)
                        .onSuccess { list ->
                            _uiState.value = _uiState.value.copy(authors = list, isLoadingAuthors = false)
                        }
                        .onFailure { error ->
                            _uiState.value = _uiState.value.copy(
                                isLoadingAuthors = false,
                                error = if (error.isNetworkTimeout()) {
                                    "Author search timed out. Please retry."
                                } else {
                                    "Couldn't load authors. Check your connection and retry."
                                }
                            )
                        }
                }
            } catch (_: TimeoutCancellationException) {
                _uiState.value = _uiState.value.copy(
                    isLoadingAuthors = false,
                    error = "Author search timed out. Please retry."
                )
            }
        }
    }

    fun selectAuthor(author: String) {
        _uiState.value = _uiState.value.copy(
            step = AddBookStep.BOOKS,
            selectedAuthor = author,
            isGlobalSearchActive = false,
            skippedFromStep = null,
            page = 0,
            books = emptyList(),
            canLoadMore = true
        )
        fetchBooksPage(page = 0, append = false)
    }

    /**
     * Transient skip from Genre step to popular books across all genres.
     */
    fun skipToPopularAllGenres() {
        _uiState.value = _uiState.value.copy(
            step = AddBookStep.BOOKS,
            selectedGenre = null,
            selectedAuthor = null,
            isGlobalSearchActive = false,
            skippedFromStep = AddBookStep.GENRE,
            page = 0,
            books = emptyList(),
            canLoadMore = true
        )
        fetchBooksPage(page = 0, append = false)
    }

    /**
     * Transient skip from Author step to popular books within the selected genre.
     */
    fun skipToPopularInGenre() {
        _uiState.value = _uiState.value.copy(
            step = AddBookStep.BOOKS,
            selectedAuthor = null,
            isGlobalSearchActive = false,
            skippedFromStep = AddBookStep.AUTHOR,
            page = 0,
            books = emptyList(),
            canLoadMore = true
        )
        fetchBooksPage(page = 0, append = false)
    }

    fun updateGlobalSearch(query: String) {
        _uiState.value = _uiState.value.copy(globalSearchQuery = query)
    }

    fun executeGlobalSearch(query: String = _uiState.value.globalSearchQuery) {
        val clean = query.trim()
        if (clean.isEmpty()) return
        _uiState.value = _uiState.value.copy(
            globalSearchQuery = clean,
            isGlobalSearchActive = true,
            step = AddBookStep.BOOKS,
            page = 0,
            books = emptyList(),
            canLoadMore = true
        )
        fetchBooksPage(page = 0, append = false)
    }

    fun toggleFreeOnly(enabled: Boolean) {
        _uiState.value = _uiState.value.copy(
            freeOnly = enabled,
            page = 0,
            books = emptyList(),
            canLoadMore = true
        )
        if (_uiState.value.step == AddBookStep.BOOKS) {
            fetchBooksPage(page = 0, append = false)
        }
    }

    fun loadNextPage() {
        val state = _uiState.value
        if (state.isLoadingBooks || state.isLoadingMore || !state.canLoadMore) return
        fetchBooksPage(page = state.page + 1, append = true)
    }

    fun retry() {
        when (_uiState.value.step) {
            AddBookStep.AUTHOR -> _uiState.value.selectedGenre?.let {
                loadAuthors(it, _uiState.value.authorSearchQuery)
            }
            AddBookStep.BOOKS -> fetchBooksPage(page = 0, append = false)
            else -> Unit
        }
    }

    fun navigateBack(): Boolean {
        val state = _uiState.value
        if (state.isGlobalSearchActive) {
            _uiState.value = state.copy(isGlobalSearchActive = false, step = AddBookStep.GENRE)
            return true
        }
        return when (state.step) {
            AddBookStep.BOOKS -> {
                val target = state.skippedFromStep ?: if (state.selectedAuthor != null) AddBookStep.AUTHOR else AddBookStep.GENRE
                _uiState.value = state.copy(step = target, skippedFromStep = null, error = null)
                true
            }
            AddBookStep.AUTHOR -> {
                _uiState.value = state.copy(step = AddBookStep.GENRE, error = null)
                true
            }
            AddBookStep.GENRE -> {
                _uiState.value = state.copy(step = AddBookStep.CHOICE, error = null)
                true
            }
            AddBookStep.CHOICE -> false
        }
    }

    private fun fetchBooksPage(page: Int, append: Boolean) {
        activeJob?.cancel()
        val state = _uiState.value
        activeJob = viewModelScope.launch {
            if (append) {
                _uiState.value = state.copy(isLoadingMore = true, error = null)
            } else {
                _uiState.value = state.copy(isLoadingBooks = true, error = null)
            }

            try {
                val result = withTimeout(25_000L) {
                    when {
                        state.isGlobalSearchActive -> discoveryRepository.searchBooks(
                            query = state.globalSearchQuery,
                            page = page,
                            freeOnly = state.freeOnly
                        )
                        state.selectedAuthor != null -> discoveryRepository.searchBooks(
                            query = "inauthor:\"${state.selectedAuthor}\"",
                            page = page,
                            freeOnly = state.freeOnly
                        )
                        else -> discoveryRepository.getPopularBooks(
                            genre = state.selectedGenre,
                            page = page,
                            freeOnly = state.freeOnly
                        )
                    }
                }

                result.onSuccess { fetched ->
                    val marked = fetched.map { b ->
                        b.copy(onShelf = shelfIds.contains(b.id) || (b.isbn != null && shelfIds.contains(b.isbn)))
                    }
                    val combined = if (append) (state.books + marked).distinctBy { it.id } else marked
                    _uiState.value = _uiState.value.copy(
                        books = combined,
                        page = page,
                        canLoadMore = fetched.size >= 32,
                        isLoadingBooks = false,
                        isLoadingMore = false,
                        error = null
                    )
                }.onFailure { error ->
                    _uiState.value = _uiState.value.copy(
                        isLoadingBooks = false,
                        isLoadingMore = false,
                        error = if (error.isNetworkTimeout()) {
                            "Catalogue request timed out. Please retry."
                        } else {
                            "Couldn't load books right now. Check your connection and retry."
                        }
                    )
                }
            } catch (_: TimeoutCancellationException) {
                _uiState.value = _uiState.value.copy(
                    isLoadingBooks = false,
                    isLoadingMore = false,
                    error = "Catalogue request timed out. Please retry."
                )
            }
        }
    }
}


/**
 * OkHttp call/read timeouts surface as InterruptedIOException (including
 * SocketTimeoutException), before the surrounding coroutine deadline expires.
 */
private fun Throwable.isNetworkTimeout(): Boolean {
    var current: Throwable? = this
    val seen = mutableSetOf<Throwable>()
    while (current != null && seen.add(current)) {
        if (current is InterruptedIOException) return true
        current = current.cause
    }
    return false
}
