package com.pooks.app.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.pooks.app.data.model.BookDetail
import com.pooks.app.data.model.BookEntity
import com.pooks.app.data.model.DiscoveryBook
import com.pooks.app.data.model.DownloadOption
import com.pooks.app.data.repository.AuthRepository
import com.pooks.app.data.repository.DiscoveryRepository
import com.pooks.app.data.repository.DownloadRepository
import com.pooks.app.data.repository.LibraryRepository
import com.pooks.app.data.repository.SyncRepository
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

sealed class BookInfoLoadState {
    data object Loading : BookInfoLoadState()
    data class Loaded(val detail: BookDetail) : BookInfoLoadState()
    data class Error(val message: String) : BookInfoLoadState()
}

class BookInfoViewModel(
    private val discoveryRepository: DiscoveryRepository,
    private val libraryRepository: LibraryRepository,
    private val downloadRepository: DownloadRepository,
    private val authRepository: AuthRepository,
    private val syncRepository: SyncRepository
) : ViewModel() {

    private val _loadState = MutableStateFlow<BookInfoLoadState>(BookInfoLoadState.Loading)
    val loadState: StateFlow<BookInfoLoadState> = _loadState.asStateFlow()

    private val _showTriangularLoader = MutableStateFlow(false)
    val showTriangularLoader: StateFlow<Boolean> = _showTriangularLoader.asStateFlow()

    private val _libraryBook = MutableStateFlow<BookEntity?>(null)
    val libraryBook: StateFlow<BookEntity?> = _libraryBook.asStateFlow()

    private val _selectedDownloadOption = MutableStateFlow<DownloadOption?>(null)
    val selectedDownloadOption: StateFlow<DownloadOption?> = _selectedDownloadOption.asStateFlow()

    private val _actionMessage = MutableStateFlow<String?>(null)
    val actionMessage: StateFlow<String?> = _actionMessage.asStateFlow()

    private var loadJob: Job? = null
    private var loaderTimerJob: Job? = null
    private var observeBookJob: Job? = null

    fun loadBook(bookId: String, seed: DiscoveryBook? = null) {
        cancelInFlight()
        _loadState.value = BookInfoLoadState.Loading
        _showTriangularLoader.value = false
        _actionMessage.value = null
        _selectedDownloadOption.value = null

        observeBookJob = viewModelScope.launch {
            libraryRepository.observeBookById(bookId).collect { book ->
                _libraryBook.value = book
            }
        }

        // Fade in triangular pulse loader strictly after 1.5 s of loading
        loaderTimerJob = viewModelScope.launch {
            delay(1_500L)
            if (_loadState.value is BookInfoLoadState.Loading) {
                _showTriangularLoader.value = true
            }
        }

        // 10 s timeout or load error -> "Couldn't load this book" with Retry and Back
        loadJob = viewModelScope.launch {
            val result = withTimeoutOrNull(10_000L) {
                discoveryRepository.loadBookDetail(bookId, seed)
            }
            loaderTimerJob?.cancel()
            _showTriangularLoader.value = false

            when {
                result == null -> _loadState.value = BookInfoLoadState.Error("Couldn't load this book")
                result.isSuccess -> {
                    val detail = result.getOrThrow()
                    _selectedDownloadOption.value = detail.downloadOptions.firstOrNull()
                    _loadState.value = BookInfoLoadState.Loaded(detail)
                }
                else -> _loadState.value = BookInfoLoadState.Error("Couldn't load this book")
            }
        }
    }

    fun selectDownloadOption(option: DownloadOption) {
        _selectedDownloadOption.value = option
    }

    fun addToLibrary() {
        val loaded = (_loadState.value as? BookInfoLoadState.Loaded)?.detail ?: return
        viewModelScope.launch {
            val existing = libraryRepository.getBookById(loaded.id)
            val now = System.currentTimeMillis()
            val book = existing?.copy(onShelf = true, updatedAt = now) ?: BookEntity(
                id = loaded.id,
                title = loaded.title,
                author = loaded.author,
                isbn = loaded.isbn,
                googleBooksId = loaded.googleBooksId,
                openLibraryKey = loaded.openLibraryKey,
                googleBooksUrl = loaded.googleBooksUrl,
                description = loaded.description,
                publishedYear = loaded.publishedYear,
                pageCount = loaded.pageCount,
                language = loaded.language,
                rating = loaded.rating,
                categoriesCsv = loaded.categories.joinToString("|"),
                coverUrl = loaded.coverUrl,
                localCoverPath = loaded.localCoverPath,
                dominantColor = loaded.dominantColor,
                source = loaded.source.name,
                shelfOrder = libraryRepository.getNextShelfOrder(),
                addedAt = now,
                updatedAt = now,
                onShelf = true
            )
            libraryRepository.upsertBook(book)
            if (authRepository.currentUser.value != null) {
                syncRepository.pushBookMetadata(book)
            }
            _actionMessage.value = "Added to your shelf"
        }
    }

    fun startDownload() {
        val loaded = (_loadState.value as? BookInfoLoadState.Loaded)?.detail ?: return
        val option = _selectedDownloadOption.value ?: loaded.downloadOptions.firstOrNull() ?: return
        viewModelScope.launch {
            val res = downloadRepository.enqueueDownload(loaded, option)
            res.onSuccess {
                _actionMessage.value = "Download started"
            }.onFailure { err ->
                _actionMessage.value = err.localizedMessage ?: "Couldn't start download"
            }
        }
    }

    fun cancelDownload() {
        val loaded = (_loadState.value as? BookInfoLoadState.Loaded)?.detail ?: return
        viewModelScope.launch {
            downloadRepository.cancelDownload(loaded.id)
            _actionMessage.value = "Download cancelled"
        }
    }

    fun clearMessage() {
        _actionMessage.value = null
    }

    fun cancelInFlight() {
        loadJob?.cancel()
        loaderTimerJob?.cancel()
        observeBookJob?.cancel()
        _showTriangularLoader.value = false
    }

    override fun onCleared() {
        cancelInFlight()
        super.onCleared()
    }
}
