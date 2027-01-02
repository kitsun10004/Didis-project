package com.pooks.app

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.compose.viewModel
import com.pooks.app.data.model.DiscoveryBook
import com.pooks.app.reader.ReaderActivity
import com.pooks.app.reader.OnlineBookActivity
import com.pooks.app.ui.components.AddBookPanel
import com.pooks.app.ui.components.BookOpeningOrigin
import com.pooks.app.ui.components.BookOpeningOverlay
import com.pooks.app.ui.components.ImportMetadataDialog
import com.pooks.app.ui.components.LaunchLoaderOverlay
import com.pooks.app.ui.screens.BookshelfScreen
import com.pooks.app.ui.screens.InfoScreen
import com.pooks.app.ui.screens.LoginScreen
import com.pooks.app.ui.screens.SettingsScreen
import com.pooks.app.ui.theme.CoolCerulean
import com.pooks.app.ui.theme.PooksTheme
import com.pooks.app.ui.viewmodel.AddBookViewModel
import com.pooks.app.ui.viewmodel.BookInfoLoadState
import com.pooks.app.ui.viewmodel.BookInfoViewModel
import com.pooks.app.ui.viewmodel.BookshelfViewModel
import com.pooks.app.ui.viewmodel.LaunchDestination
import com.pooks.app.ui.viewmodel.MainViewModel
import com.pooks.app.ui.viewmodel.SettingsViewModel

class MainActivity : FragmentActivity() {

    private var mainViewModelRef: MainViewModel? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)

        val app = application as PooksApp
        val c = app.container

        setContent {
            val mainVm: MainViewModel = viewModel(
                factory = simpleFactory {
                    MainViewModel(
                        authRepository = c.authRepository,
                        syncRepository = c.syncRepository,
                        settingsDataStore = c.settingsDataStore,
                        importManager = c.importManager
                    )
                }
            )
            mainViewModelRef = mainVm

            val bookshelfVm: BookshelfViewModel = viewModel(
                factory = simpleFactory {
                    BookshelfViewModel(
                        libraryRepository = c.libraryRepository,
                        settingsDataStore = c.settingsDataStore,
                        authRepository = c.authRepository,
                        syncRepository = c.syncRepository
                    )
                }
            )
            val addBookVm: AddBookViewModel = viewModel(
                factory = simpleFactory {
                    AddBookViewModel(
                        discoveryRepository = c.discoveryRepository,
                        libraryRepository = c.libraryRepository
                    )
                }
            )
            val infoVm: BookInfoViewModel = viewModel(
                factory = simpleFactory {
                    BookInfoViewModel(
                        discoveryRepository = c.discoveryRepository,
                        libraryRepository = c.libraryRepository,
                        downloadRepository = c.downloadRepository,
                        authRepository = c.authRepository,
                        syncRepository = c.syncRepository
                    )
                }
            )
            val settingsVm: SettingsViewModel = viewModel(
                factory = simpleFactory {
                    SettingsViewModel(
                        context = applicationContext,
                        settingsDataStore = c.settingsDataStore,
                        libraryRepository = c.libraryRepository,
                        cacheDao = c.database.cacheDao(),
                        gutenbergCatalogRepository = c.gutenbergCatalogRepository,
                        authRepository = c.authRepository,
                        syncRepository = c.syncRepository
                    )
                }
            )

            val prefs by mainVm.preferences.collectAsState()

            LaunchedEffect(Unit) {
                mainVm.runLaunchSequence(this@MainActivity)
                handleIncomingIntent(intent, mainVm)
            }

            PooksTheme(
                themeMode = prefs.themeMode,
                reduceAnimationsPref = prefs.reduceAnimations
            ) {
                PooksRootApp(
                    mainVm = mainVm,
                    bookshelfVm = bookshelfVm,
                    addBookVm = addBookVm,
                    infoVm = infoVm,
                    settingsVm = settingsVm
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        mainViewModelRef?.let { handleIncomingIntent(intent, it) }
    }

    private fun handleIncomingIntent(intent: Intent?, mainVm: MainViewModel) {
        if (intent?.action == Intent.ACTION_VIEW) {
            val uri: Uri? = intent.data
            if (uri != null) {
                mainVm.stageImportFromUri(uri)
            }
        }
    }
}

private enum class ActiveOverlay {
    NONE,
    SETTINGS
}

@Composable
private fun PooksRootApp(
    mainVm: MainViewModel,
    bookshelfVm: BookshelfViewModel,
    addBookVm: AddBookViewModel,
    infoVm: BookInfoViewModel,
    settingsVm: SettingsViewModel
) {
    val context = LocalContext.current
    val destination by mainVm.destination.collectAsState()
    val launchError by mainVm.launchError.collectAsState()
    val currentUser by mainVm.currentUser.collectAsState()
    val prefs by mainVm.preferences.collectAsState()
    val authUiState by mainVm.authUiState.collectAsState()
    val pendingImport by mainVm.pendingImport.collectAsState()
    val importError by mainVm.importError.collectAsState()
    val isImporting by mainVm.isImporting.collectAsState()

    val books by bookshelfVm.books.collectAsState()
    val continueBook by bookshelfVm.continueReadingBook.collectAsState()
    val sortOrder by bookshelfVm.sortOrder.collectAsState()
    val isReorderMode by bookshelfVm.isReorderMode.collectAsState()
    val recentlyRemovedId by bookshelfVm.recentlyRemovedId.collectAsState()

    val addBookState by addBookVm.uiState.collectAsState()
    val infoLoadState by infoVm.loadState.collectAsState()
    val showTriangularLoader by infoVm.showTriangularLoader.collectAsState()
    val infoLibraryBook by infoVm.libraryBook.collectAsState()
    val selectedDownloadOption by infoVm.selectedDownloadOption.collectAsState()
    val infoActionMessage by infoVm.actionMessage.collectAsState()

    val storage by settingsVm.storage.collectAsState()
    val gutenbergCount by settingsVm.gutenbergCount.collectAsState()
    val settingsMessage by settingsVm.statusMessage.collectAsState()
    val settingsBusy by settingsVm.isBusy.collectAsState()

    var showLaunchOverlay by remember { mutableStateOf(true) }
    var showAddBookPanel by remember { mutableStateOf(false) }
    var activeOverlay by remember { mutableStateOf(ActiveOverlay.NONE) }
    var newlyAddedBookId by remember { mutableStateOf<String?>(null) }

    // 3D book opening animation & Info page state
    var openingOrigin by remember { mutableStateOf<BookOpeningOrigin?>(null) }
    var openingSeed by remember { mutableStateOf<DiscoveryBook?>(null) }
    var showInfoPage by remember { mutableStateOf(false) }

    val snackbarHostState = remember { SnackbarHostState() }

    // Android 13+ notification permission launcher for downloads
    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { /* proceed with download regardless */ }

    // SAF file picker for EPUB & PDF import
    val filePickerLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            showAddBookPanel = false
            mainVm.stageImportFromUri(uri)
        }
    }

    val openSafPicker: () -> Unit = {
        filePickerLauncher.launch(arrayOf("application/epub+zip", "application/pdf"))
    }

    val openBookWithAnimation: (BookOpeningOrigin, DiscoveryBook?) -> Unit = { origin, seed ->
        openingOrigin = origin
        openingSeed = seed
        showInfoPage = false
        infoVm.loadBook(origin.bookId, seed)
    }

    LaunchedEffect(importError) {
        if (importError != null) {
            snackbarHostState.showSnackbar(importError!!)
            mainVm.clearImportError()
        }
    }

    LaunchedEffect(launchError) {
        if (launchError != null && !showLaunchOverlay) {
            snackbarHostState.showSnackbar(launchError!!)
            mainVm.clearLaunchError()
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        // Primary destinations: Login or Bookshelf
        when (destination) {
            LaunchDestination.SPLASH -> Unit
            LaunchDestination.LOGIN -> LoginScreen(
                uiState = authUiState,
                onContinueWithGoogle = { mainVm.continueWithGoogle(context) },
                onOpenPhoneLogin = { mainVm.openPhoneLoginMode() },
                onExitPhoneLogin = { mainVm.exitPhoneLoginMode() },
                onEditPhoneNumber = { mainVm.editPhoneNumber() },
                onPhoneDigitsChange = { mainVm.updatePhoneDigits(it) },
                onSendOtp = { mainVm.sendIndiaOtp(context, isResend = false) },
                onResendOtp = { mainVm.sendIndiaOtp(context, isResend = true) },
                onOtpChange = { mainVm.updateOtpCode(it) },
                onVerifyOtp = { mainVm.verifyPhoneOtp() },
                onContinueAsGuest = { mainVm.continueAsGuest() }
            )
            LaunchDestination.HOME -> BookshelfScreen(
                books = books,
                continueReadingBook = continueBook,
                sortOrder = sortOrder,
                isReorderMode = isReorderMode,
                recentlyRemovedId = recentlyRemovedId,
                newlyAddedBookId = newlyAddedBookId,
                onAddClick = {
                    addBookVm.resetOnOpen() // Never persist Skip taps
                    showAddBookPanel = true
                },
                onSearchClick = {
                    addBookVm.resetOnOpen()
                    addBookVm.startFindBook()
                    showAddBookPanel = true
                },
                onSettingsClick = {
                    settingsVm.refreshStorage()
                    activeOverlay = ActiveOverlay.SETTINGS
                },
                onSortSelected = { bookshelfVm.setSortOrder(it) },
                onToggleReorderMode = { bookshelfVm.setReorderMode(it) },
                onMoveBook = { from, to -> bookshelfVm.moveBook(from, to) },
                onBookTap = { origin -> openBookWithAnimation(origin, null) },
                onContinueReadingTap = { book ->
                    if (book.isDownloaded) {
                        context.startActivity(ReaderActivity.createIntent(context, book.id))
                    } else {
                        openBookWithAnimation(
                            BookOpeningOrigin(
                                bookId = book.id,
                                title = book.title,
                                author = book.author,
                                coverUrl = book.coverUrl,
                                localCoverPath = book.localCoverPath,
                                dominantColor = book.dominantColor,
                                originBounds = androidx.compose.ui.geometry.Rect.Zero,
                                fromSpine = false
                            ),
                            null
                        )
                    }
                },
                onRemoveBook = { bookshelfVm.removeFromShelf(it) },
                onUndoRemove = { bookshelfVm.undoRemove(it) },
                onClearRecentlyRemoved = { bookshelfVm.clearRecentlyRemoved() },
                onDeleteFile = { bookshelfVm.deleteDownloadedFile(it) },
                onDominantColorExtracted = { id, color -> bookshelfVm.updateDominantColor(id, color) }
            )
        }

        // Settings overlay
        AnimatedVisibility(
            visible = activeOverlay == ActiveOverlay.SETTINGS,
            enter = fadeIn(),
            exit = fadeOut()
        ) {
            BackHandler { activeOverlay = ActiveOverlay.NONE }
            SettingsScreen(
                user = currentUser,
                preferences = prefs,
                storage = storage,
                gutenbergCount = gutenbergCount,
                statusMessage = settingsMessage,
                isBusy = settingsBusy,
                onBack = { activeOverlay = ActiveOverlay.NONE },
                onThemeModeChange = { settingsVm.setThemeMode(it) },
                onWifiOnlyChange = { settingsVm.setWifiOnly(it) },
                onReduceAnimationsChange = { settingsVm.setReduceAnimations(it) },
                onClearCache = { settingsVm.clearCache() },
                onRefreshCatalog = { settingsVm.refreshGutenbergCatalog() },
                onSyncNow = { settingsVm.syncNow() },
                onSignInClick = {
                    activeOverlay = ActiveOverlay.NONE
                    mainVm.openLoginScreen()
                },
                onSignOut = {
                    settingsVm.signOut {
                        activeOverlay = ActiveOverlay.NONE
                        mainVm.openLoginScreen()
                    }
                },
                onDeleteAccount = {
                    settingsVm.deleteAccount {
                        activeOverlay = ActiveOverlay.NONE
                        mainVm.openLoginScreen()
                    }
                },
                onMessageShown = { settingsVm.clearMessage() }
            )
        }

        // Add-a-Book floating bottom panel
        AnimatedVisibility(
            visible = showAddBookPanel && openingOrigin == null && !showInfoPage,
            enter = fadeIn(),
            exit = fadeOut()
        ) {
            AddBookPanel(
                state = addBookState,
                onFindBook = { addBookVm.startFindBook() },
                onImportFile = openSafPicker,
                onSelectGenre = { addBookVm.selectGenre(it) },
                onSkipAllGenres = { addBookVm.skipToPopularAllGenres() },
                onAuthorSearchChange = { addBookVm.updateAuthorSearch(it) },
                onSelectAuthor = { addBookVm.selectAuthor(it) },
                onSkipInGenre = { addBookVm.skipToPopularInGenre() },
                onGlobalSearchChange = { addBookVm.updateGlobalSearch(it) },
                onGlobalSearchSubmit = { addBookVm.executeGlobalSearch() },
                onToggleFreeOnly = { addBookVm.toggleFreeOnly(it) },
                onLoadNextPage = { addBookVm.loadNextPage() },
                onRetry = { addBookVm.retry() },
                onSelectBook = { book, rect ->
                    openBookWithAnimation(
                        BookOpeningOrigin(
                            bookId = book.id,
                            title = book.title,
                            author = book.author,
                            coverUrl = book.coverUrl,
                            localCoverPath = null,
                            dominantColor = null,
                            originBounds = rect,
                            fromSpine = false
                        ),
                        book
                    )
                },
                onBack = { addBookVm.navigateBack() },
                onDismiss = { showAddBookPanel = false }
            )
        }

        // Info Page
        if (showInfoPage && infoLoadState is BookInfoLoadState.Loaded) {
            val detail = (infoLoadState as BookInfoLoadState.Loaded).detail
            BackHandler {
                showInfoPage = false
                openingOrigin = null
                infoVm.cancelInFlight()
            }
            InfoScreen(
                detail = detail,
                libraryBook = infoLibraryBook,
                selectedOption = selectedDownloadOption,
                actionMessage = infoActionMessage,
                onBack = {
                    showInfoPage = false
                    openingOrigin = null
                    infoVm.cancelInFlight()
                },
                onAddToLibrary = {
                    infoVm.addToLibrary()
                    newlyAddedBookId = detail.id
                },
                onSelectDownloadOption = { infoVm.selectDownloadOption(it) },
                onDownloadClick = {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        val granted = ContextCompat.checkSelfPermission(
                            context,
                            Manifest.permission.POST_NOTIFICATIONS
                        ) == PackageManager.PERMISSION_GRANTED
                        if (!granted) {
                            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        }
                    }
                    infoVm.startDownload()
                },
                onCancelDownload = { infoVm.cancelDownload() },
                onReadClick = {
                    context.startActivity(ReaderActivity.createIntent(context, detail.id))
                },
                onReadOnline = {
                    context.startActivity(OnlineBookActivity.createIntent(context, detail.id, detail.title))
                },
                onImportOwnFile = openSafPicker,
                onOpenRelatedBook = { related ->
                    openBookWithAnimation(
                        BookOpeningOrigin(
                            bookId = related.id,
                            title = related.title,
                            author = related.author,
                            coverUrl = related.coverUrl,
                            localCoverPath = null,
                            dominantColor = null,
                            originBounds = androidx.compose.ui.geometry.Rect.Zero,
                            fromSpine = false
                        ),
                        related
                    )
                },
                onMessageShown = { infoVm.clearMessage() }
            )
        }

        // 3D Book opening animation overlay
        val activeOrigin = openingOrigin
        if (activeOrigin != null && !showInfoPage) {
            val errorMsg = (infoLoadState as? BookInfoLoadState.Error)?.message
            BookOpeningOverlay(
                origin = activeOrigin,
                isLoaded = infoLoadState is BookInfoLoadState.Loaded,
                showTriangularLoader = showTriangularLoader,
                errorMessage = errorMsg,
                onReadyToRevealInfo = { showInfoPage = true },
                onRetry = { infoVm.loadBook(activeOrigin.bookId, openingSeed) },
                onReverseComplete = {
                    infoVm.cancelInFlight()
                    openingOrigin = null
                    showInfoPage = false
                }
            )
        }

        // Importing indicator
        if (isImporting) {
            Surface(
                color = MaterialTheme.colorScheme.scrim.copy(alpha = 0.3f),
                modifier = Modifier.fillMaxSize()
            ) {
                Box(contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = CoolCerulean)
                }
            }
        }

        // Metadata edit dialog before saving imported EPUB/PDF
        pendingImport?.let { pending ->
            ImportMetadataDialog(
                pending = pending,
                onConfirm = { title, author ->
                    mainVm.confirmImport(title, author) { saved ->
                        newlyAddedBookId = saved.id
                        showAddBookPanel = false
                    }
                },
                onDismiss = { mainVm.cancelImport() }
            )
        }

        // Launch loader ring (0.8s min, 8s max, disperses outward smoothly)
        if (showLaunchOverlay) {
            LaunchLoaderOverlay(
                isExiting = destination != LaunchDestination.SPLASH,
                onExitFinished = { showLaunchOverlay = false }
            )
        }

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 16.dp)
        )
    }
}

private inline fun <reified T : ViewModel> simpleFactory(crossinline creator: () -> T): ViewModelProvider.Factory {
    return object : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <VM : ViewModel> create(modelClass: Class<VM>): VM = creator() as VM
    }
}
