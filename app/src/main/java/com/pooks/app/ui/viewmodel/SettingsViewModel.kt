package com.pooks.app.ui.viewmodel

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.pooks.app.data.local.CacheDao
import com.pooks.app.data.local.SettingsDataStore
import com.pooks.app.data.model.AppPreferences
import com.pooks.app.data.model.ThemeMode
import com.pooks.app.data.repository.AuthRepository
import com.pooks.app.data.repository.GutenbergCatalogRepository
import com.pooks.app.data.repository.LibraryRepository
import com.pooks.app.data.repository.SyncRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

data class StorageBreakdown(
    val booksBytes: Long = 0L,
    val cacheBytes: Long = 0L,
    val coversBytes: Long = 0L
)

class SettingsViewModel(
    private val context: Context,
    private val settingsDataStore: SettingsDataStore,
    private val libraryRepository: LibraryRepository,
    private val cacheDao: CacheDao,
    private val gutenbergCatalogRepository: GutenbergCatalogRepository,
    private val authRepository: AuthRepository,
    private val syncRepository: SyncRepository
) : ViewModel() {

    val preferences: StateFlow<AppPreferences> = settingsDataStore.preferences
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), AppPreferences())

    private val _storage = MutableStateFlow(StorageBreakdown())
    val storage: StateFlow<StorageBreakdown> = _storage.asStateFlow()

    private val _gutenbergCount = MutableStateFlow(0)
    val gutenbergCount: StateFlow<Int> = _gutenbergCount.asStateFlow()

    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    init {
        refreshStorage()
    }

    fun refreshStorage() {
        viewModelScope.launch {
            val breakdown = withContext(Dispatchers.IO) {
                val booksBytes = libraryRepository.getTotalBookStorageBytes()
                val coversBytes = directorySize(File(context.filesDir, "covers"))
                val cacheBytes = directorySize(context.cacheDir) + cacheDao.getCacheSizeBytes()
                StorageBreakdown(booksBytes, cacheBytes, coversBytes)
            }
            _storage.value = breakdown
            _gutenbergCount.value = gutenbergCatalogRepository.getCatalogCount()
        }
    }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch { settingsDataStore.setThemeMode(mode) }
    }

    fun setWifiOnly(enabled: Boolean) {
        viewModelScope.launch { settingsDataStore.setWifiOnlyDownloads(enabled) }
    }

    fun setReduceAnimations(enabled: Boolean) {
        viewModelScope.launch { settingsDataStore.setReduceAnimations(enabled) }
    }

    fun clearCache() {
        viewModelScope.launch {
            _isBusy.value = true
            withContext(Dispatchers.IO) {
                cacheDao.clearCache()
                runCatching { File(context.cacheDir, "image_cache").deleteRecursively() }
                runCatching { File(context.cacheDir, "http_cache").deleteRecursively() }
                runCatching { File(context.cacheDir, "import_tmp").deleteRecursively() }
            }
            refreshStorage()
            _isBusy.value = false
            _statusMessage.value = "Cache cleared. Your downloaded books are safe."
        }
    }

    fun refreshGutenbergCatalog() {
        viewModelScope.launch {
            _isBusy.value = true
            val res = gutenbergCatalogRepository.ensureCatalogFresh(forceRefresh = true)
            _isBusy.value = false
            res.onSuccess { count ->
                _gutenbergCount.value = count
                _statusMessage.value = "Gutendex catalogue checked ($count titles available)."
            }.onFailure { err ->
                _statusMessage.value = "Catalog update failed: ${err.localizedMessage ?: "check connection"}"
            }
        }
    }

    fun syncNow() {
        if (authRepository.currentUser.value == null) {
            _statusMessage.value = "Sign in to sync your shelf across devices."
            return
        }
        viewModelScope.launch {
            _isBusy.value = true
            val res = syncRepository.mergeAndSyncLibrary()
            _isBusy.value = false
            res.onSuccess { count ->
                _statusMessage.value = "Synced $count books."
            }.onFailure {
                _statusMessage.value = "Sync failed. Changes stay saved on your device."
            }
        }
    }

    fun signOut(onDone: () -> Unit) {
        viewModelScope.launch {
            _isBusy.value = true
            authRepository.signOut()
            settingsDataStore.setGuestMode(true)
            _isBusy.value = false
            onDone()
        }
    }

    fun deleteAccount(onDone: () -> Unit) {
        viewModelScope.launch {
            _isBusy.value = true
            val cloudDeletion = syncRepository.deleteUserCloudData()
            if (cloudDeletion.isFailure) {
                _isBusy.value = false
                _statusMessage.value = cloudDeletion.exceptionOrNull()?.localizedMessage
                    ?: "Couldn't delete synced library data. Your account is still active; try again."
                return@launch
            }

            val res = authRepository.deleteAccount()
            _isBusy.value = false
            res.onSuccess {
                settingsDataStore.setGuestMode(true)
                _statusMessage.value = "Account deleted."
                onDone()
            }.onFailure { err ->
                _statusMessage.value = err.localizedMessage ?: "Couldn't delete account."
            }
        }
    }

    fun clearMessage() {
        _statusMessage.value = null
    }

    private fun directorySize(dir: File): Long {
        if (!dir.exists()) return 0L
        var total = 0L
        dir.walkTopDown().forEach { f ->
            if (f.isFile) total += f.length()
        }
        return total
    }
}
