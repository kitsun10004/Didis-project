package com.pooks.app.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.pooks.app.data.local.SettingsDataStore
import com.pooks.app.data.model.BookEntity
import com.pooks.app.data.model.SortOrder
import com.pooks.app.data.repository.AuthRepository
import com.pooks.app.data.repository.LibraryRepository
import com.pooks.app.data.repository.SyncRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@OptIn(ExperimentalCoroutinesApi::class)
class BookshelfViewModel(
    private val libraryRepository: LibraryRepository,
    private val settingsDataStore: SettingsDataStore,
    private val authRepository: AuthRepository,
    private val syncRepository: SyncRepository
) : ViewModel() {

    val sortOrder: StateFlow<SortOrder> = settingsDataStore.preferences
        .map { it.sortOrder }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), SortOrder.CUSTOM)

    val books: StateFlow<List<BookEntity>> = sortOrder
        .flatMapLatest { order -> libraryRepository.observeShelfBooks(order) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val continueReadingBook: StateFlow<BookEntity?> = libraryRepository.observeMostRecentlyOpened()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    private val _isReorderMode = MutableStateFlow(false)
    val isReorderMode: StateFlow<Boolean> = _isReorderMode.asStateFlow()

    private val _recentlyRemovedId = MutableStateFlow<String?>(null)
    val recentlyRemovedId: StateFlow<String?> = _recentlyRemovedId.asStateFlow()

    fun setSortOrder(order: SortOrder) {
        viewModelScope.launch {
            settingsDataStore.setSortOrder(order)
        }
    }

    fun setReorderMode(enabled: Boolean) {
        _isReorderMode.value = enabled
        if (enabled && sortOrder.value != SortOrder.CUSTOM) {
            setSortOrder(SortOrder.CUSTOM)
        }
    }

    fun moveBook(fromIndex: Int, toIndex: Int) {
        val current = books.value.toMutableList()
        if (fromIndex !in current.indices || toIndex !in current.indices || fromIndex == toIndex) return
        val moved = current.removeAt(fromIndex)
        current.add(toIndex, moved)
        viewModelScope.launch {
            libraryRepository.reorderBooks(current.map { it.id })
        }
    }

    fun removeFromShelf(bookId: String) {
        viewModelScope.launch {
            libraryRepository.removeFromShelf(bookId)
            _recentlyRemovedId.value = bookId
            if (authRepository.currentUser.value != null) {
                libraryRepository.getBookById(bookId)?.let { syncRepository.pushBookMetadata(it) }
            }
        }
    }

    fun undoRemove(bookId: String) {
        viewModelScope.launch {
            libraryRepository.restoreToShelf(bookId)
            if (_recentlyRemovedId.value == bookId) _recentlyRemovedId.value = null
            if (authRepository.currentUser.value != null) {
                libraryRepository.getBookById(bookId)?.let { syncRepository.pushBookMetadata(it) }
            }
        }
    }

    fun clearRecentlyRemoved() {
        _recentlyRemovedId.value = null
    }

    fun deleteDownloadedFile(bookId: String) {
        viewModelScope.launch {
            libraryRepository.deleteDownloadedFile(bookId)
        }
    }

    fun updateDominantColor(bookId: String, colorInt: Int) {
        viewModelScope.launch {
            libraryRepository.updateDominantColor(bookId, colorInt)
        }
    }
}
