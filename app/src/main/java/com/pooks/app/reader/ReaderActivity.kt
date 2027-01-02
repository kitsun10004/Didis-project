package com.pooks.app.reader

import android.content.Context
import android.content.Intent
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.os.Bundle
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import androidx.activity.compose.setContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.FormatListBulleted
import androidx.compose.material.icons.outlined.BookmarkAdd
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.Brightness6
import androidx.compose.material.icons.outlined.MoreHoriz
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.RecordVoiceOver
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.SkipNext
import androidx.compose.material.icons.outlined.SkipPrevious
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.lifecycleScope
import com.pooks.app.PooksApp
import com.pooks.app.data.model.EpubTheme
import com.pooks.app.data.model.ReaderScrollMode
import com.pooks.app.data.model.ReaderSettings
import com.pooks.app.ui.theme.CoolCerulean
import com.pooks.app.ui.theme.PooksTheme
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlin.math.roundToInt
import org.json.JSONObject
import org.readium.adapter.pdfium.navigator.PdfiumEngineProvider
import org.readium.adapter.pdfium.navigator.PdfiumPreferences
import org.readium.r2.shared.ExperimentalReadiumApi
import org.readium.r2.navigator.Navigator
import org.readium.r2.navigator.preferences.Configurable
import org.readium.r2.navigator.epub.EpubNavigatorFactory
import org.readium.r2.navigator.epub.EpubNavigatorFragment
import org.readium.r2.navigator.epub.EpubPreferences
import org.readium.r2.navigator.pdf.PdfNavigatorFactory
import org.readium.r2.navigator.pdf.PdfNavigatorFragment
import org.readium.r2.navigator.preferences.Axis
import org.readium.r2.navigator.preferences.Fit
import org.readium.r2.navigator.preferences.FontFamily
import org.readium.r2.navigator.preferences.Theme
import org.readium.r2.shared.publication.Locator
import org.readium.r2.shared.publication.Publication

@OptIn(ExperimentalReadiumApi::class, ExperimentalMaterial3Api::class)
class ReaderActivity : FragmentActivity() {

    companion object {
        const val EXTRA_BOOK_ID = "extra_book_id"
        private val CONTAINER_VIEW_ID = View.generateViewId()

        fun createIntent(context: Context, bookId: String): Intent =
            Intent(context, ReaderActivity::class.java).putExtra(EXTRA_BOOK_ID, bookId)
    }

    private lateinit var viewModel: ReaderViewModel
    private lateinit var ttsController: TtsReadAloudController
    private var navigator: Navigator? = null
    private var fragmentContainer: FrameLayout? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)

        val bookId = intent.getStringExtra(EXTRA_BOOK_ID).orEmpty()
        if (bookId.isBlank()) {
            finish()
            return
        }

        val app = application as PooksApp
        val c = app.container
        viewModel = ViewModelProvider(
            this,
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return ReaderViewModel(
                        bookId = bookId,
                        readiumEngine = c.readiumEngine,
                        libraryRepository = c.libraryRepository,
                        settingsDataStore = c.settingsDataStore,
                        authRepository = c.authRepository,
                        syncRepository = c.syncRepository
                    ) as T
                }
            }
        )[ReaderViewModel::class.java]

        ttsController = TtsReadAloudController(this)

        setContent {
            val prefs by c.settingsDataStore.preferences.collectAsState(initial = com.pooks.app.data.model.AppPreferences())
            PooksTheme(themeMode = prefs.themeMode, reduceAnimationsPref = prefs.reduceAnimations) {
                ReaderScreenContent()
            }
        }
    }

    @Composable
    private fun ReaderScreenContent() {
        val loadState by viewModel.loadState.collectAsState()
        val settings by viewModel.readerSettings.collectAsState()
        val progress by viewModel.currentProgress.collectAsState()
        val bookmarks by viewModel.bookmarks.collectAsState()
        val highlights by viewModel.highlights.collectAsState()
        val searchResults by viewModel.searchResults.collectAsState()
        val isSearching by viewModel.isSearching.collectAsState()
        val ttsState by ttsController.state.collectAsState()
        val scope = rememberCoroutineScope()

        var controlsVisible by remember { mutableStateOf(false) }
        var floatingMenuExpanded by remember { mutableStateOf(false) }
        var floatingMenuOffsetX by remember { mutableFloatStateOf(0f) }
        var floatingMenuOffsetY by remember { mutableFloatStateOf(0f) }
        var showSettingsSheet by remember { mutableStateOf(false) }
        var showTocSheet by remember { mutableStateOf(false) }
        var showSearchSheet by remember { mutableStateOf(false) }
        var showTtsBar by remember { mutableStateOf(false) }
        var showNoteDialog by remember { mutableStateOf(false) }
        var noteText by remember { mutableStateOf("") }
        var excerptText by remember { mutableStateOf("") }

        // Keep screen on & brightness control
        LaunchedEffect(settings.keepScreenOn, settings.brightness) {
            if (settings.keepScreenOn) {
                window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            } else {
                window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            }
            val lp = window.attributes
            lp.screenBrightness = if (settings.brightness >= 0f) settings.brightness.coerceIn(0.05f, 1f)
            else WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
            window.attributes = lp
        }

        // System bars immersion toggle
        LaunchedEffect(controlsVisible) {
            val controller = WindowInsetsControllerCompat(window, window.decorView)
            controller.systemBarsBehavior =
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            if (controlsVisible) {
                controller.show(WindowInsetsCompat.Type.systemBars())
            } else {
                controller.hide(WindowInsetsCompat.Type.systemBars())
            }
        }

        // Apply Readium preferences dynamically
        LaunchedEffect(settings, loadState) {
            val nav = navigator
            if (nav is EpubNavigatorFragment) {
                nav.submitPreferences(buildEpubPreferences(settings))
            } else if (nav is PdfNavigatorFragment<*, *>) {
                @Suppress("UNCHECKED_CAST")
                (nav as? Configurable<*, PdfiumPreferences>)?.submitPreferences(buildPdfPreferences(settings))
            }
            // Dim mode overlay on PDF container using hardware layer color matrix
            fragmentContainer?.let { container ->
                val isPdf = (loadState as? ReaderLoadState.Ready)?.publication?.conformsTo(Publication.Profile.PDF) == true
                if (isPdf && settings.pdfDimMode) {
                    val paint = Paint().apply {
                        colorFilter = ColorMatrixColorFilter(
                            ColorMatrix(
                                floatArrayOf(
                                    0.68f, 0f, 0f, 0f, 0f,
                                    0f, 0.70f, 0f, 0f, 0f,
                                    0f, 0f, 0.74f, 0f, 0f,
                                    0f, 0f, 0f, 1f, 0f
                                )
                            )
                        )
                    }
                    container.setLayerType(View.LAYER_TYPE_HARDWARE, paint)
                } else {
                    container.setLayerType(View.LAYER_TYPE_NONE, null)
                }
            }
        }

        Box(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
            when (val state = loadState) {
                ReaderLoadState.Loading -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            CircularProgressIndicator(color = CoolCerulean)
                            Spacer(Modifier.height(12.dp))
                            Text("Opening book...", style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }

                is ReaderLoadState.Error -> {
                    Box(modifier = Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = state.message,
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.error
                            )
                            Spacer(Modifier.height(16.dp))
                            Button(onClick = { finish() }) { Text("Back to shelf") }
                        }
                    }
                }

                is ReaderLoadState.Ready -> {
                    val isPdf = state.publication.conformsTo(Publication.Profile.PDF)

                    // Native Readium Navigator Fragment host
                    AndroidView(
                        modifier = Modifier.fillMaxSize(),
                        factory = { ctx ->
                            FrameLayout(ctx).apply {
                                id = CONTAINER_VIEW_ID
                                fragmentContainer = this
                                // Compose creates AndroidView before the view is attached to
                                // the window. FragmentManager cannot resolve the container ID
                                // until attachment, so defer the synchronous transaction.
                                post {
                                    if (isAttachedToWindow) {
                                        attachNavigatorFragment(state, settings)
                                    }
                                }
                            }
                        }
                    )

                    // Draggable reader action button, inspired by the Triple floating control.
                    // Long-press and drag the circle to reposition it; tap to open reader actions.
                    androidx.compose.foundation.layout.BoxWithConstraints(
                        modifier = Modifier.fillMaxSize()
                    ) {
                        val density = androidx.compose.ui.platform.LocalDensity.current
                        val maxDragX = with(density) { (maxWidth - 56.dp).toPx().coerceAtLeast(0f) }
                        val maxDragY = with(density) { (maxHeight - 56.dp).toPx().coerceAtLeast(0f) }
                        Column(
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .offset {
                                    IntOffset(
                                        floatingMenuOffsetX.roundToInt(),
                                        floatingMenuOffsetY.roundToInt()
                                    )
                                }
                                .padding(end = 14.dp, bottom = 18.dp)
                        ) {
                            DropdownMenu(
                                expanded = floatingMenuExpanded,
                                onDismissRequest = { floatingMenuExpanded = false }
                            ) {
                                DropdownMenuItem(
                                    text = { Text("Back to bookshelf") },
                                    leadingIcon = { Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = null) },
                                    onClick = {
                                        floatingMenuExpanded = false
                                        viewModel.syncOnExit()
                                        finish()
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("Contents & bookmarks") },
                                    leadingIcon = { Icon(Icons.AutoMirrored.Outlined.FormatListBulleted, contentDescription = null) },
                                    onClick = { floatingMenuExpanded = false; showTocSheet = true }
                                )
                                DropdownMenuItem(
                                    text = { Text("Add bookmark") },
                                    leadingIcon = { Icon(Icons.Outlined.BookmarkAdd, contentDescription = null) },
                                    onClick = { floatingMenuExpanded = false; viewModel.addBookmark() }
                                )
                                if (!isPdf) {
                                    DropdownMenuItem(
                                        text = { Text("Search in book") },
                                        leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                                        onClick = { floatingMenuExpanded = false; showSearchSheet = true }
                                    )
                                    DropdownMenuItem(
                                        text = { Text(if (showTtsBar) "Hide read-aloud controls" else "Read aloud") },
                                        leadingIcon = { Icon(Icons.Outlined.RecordVoiceOver, contentDescription = null) },
                                        onClick = {
                                            floatingMenuExpanded = false
                                            showTtsBar = !showTtsBar
                                            if (showTtsBar) {
                                                scope.launch {
                                                    val txt = viewModel.extractReadableTextFromCurrentSection()
                                                    ttsController.loadText(txt)
                                                }
                                            } else {
                                                ttsController.pause()
                                            }
                                        }
                                    )
                                }
                                DropdownMenuItem(
                                    text = { Text("Reading settings") },
                                    leadingIcon = { Icon(Icons.Outlined.Tune, contentDescription = null) },
                                    onClick = { floatingMenuExpanded = false; showSettingsSheet = true }
                                )
                                DropdownMenuItem(
                                    text = { Text(if (controlsVisible) "Hide reader controls" else "Show reader controls") },
                                    leadingIcon = { Icon(Icons.Outlined.MoreHoriz, contentDescription = null) },
                                    onClick = { floatingMenuExpanded = false; controlsVisible = !controlsVisible }
                                )
                            }
                            Surface(
                                modifier = Modifier
                                    .size(52.dp)
                                    .pointerInput(maxDragX, maxDragY) {
                                        detectDragGesturesAfterLongPress(
                                            onDrag = { change, dragAmount ->
                                                change.consume()
                                                floatingMenuOffsetX = (floatingMenuOffsetX + dragAmount.x)
                                                    .coerceIn(-maxDragX, 0f)
                                                floatingMenuOffsetY = (floatingMenuOffsetY + dragAmount.y)
                                                    .coerceIn(-maxDragY, 0f)
                                            }
                                        )
                                    }
                                    .clickable { floatingMenuExpanded = !floatingMenuExpanded }
                                    .testTag("reader_floating_menu"),
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.96f),
                                shadowElevation = 8.dp
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        Icons.Outlined.MoreHoriz,
                                        contentDescription = "Reader menu. Hold and drag to move.",
                                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.size(28.dp)
                                    )
                                }
                            }
                        }
                    }

                    // Subtle center-tap zone to toggle distraction-free controls
                    Box(
                        modifier = Modifier
                            .align(Alignment.Center)
                            .fillMaxWidth(0.38f)
                            .height(220.dp)
                            .clickable(
                                indication = null,
                                interactionSource = remember { MutableInteractionSource() }
                            ) {
                                controlsVisible = !controlsVisible
                            }
                    )

                    // Top controls overlay
                    AnimatedVisibility(
                        visible = controlsVisible,
                        enter = fadeIn(),
                        exit = fadeOut(),
                        modifier = Modifier.align(Alignment.TopCenter)
                    ) {
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.96f),
                            shadowElevation = 4.dp,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .statusBarsPadding()
                                    .padding(horizontal = 4.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                IconButton(
                                    onClick = {
                                        viewModel.syncOnExit()
                                        finish()
                                    },
                                    modifier = Modifier.testTag("reader_back")
                                ) {
                                    Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back")
                                }
                                Text(
                                    text = state.book.title,
                                    style = MaterialTheme.typography.titleMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                IconButton(onClick = { viewModel.addBookmark() }) {
                                    Icon(Icons.Outlined.BookmarkAdd, contentDescription = "Add bookmark")
                                }
                                if (!isPdf) {
                                    IconButton(onClick = { showNoteDialog = true }) {
                                        Icon(Icons.Outlined.EditNote, contentDescription = "Add highlight note")
                                    }
                                    IconButton(onClick = {
                                        showTtsBar = !showTtsBar
                                        if (showTtsBar) {
                                            scope.launch {
                                                val txt = viewModel.extractReadableTextFromCurrentSection()
                                                ttsController.loadText(txt)
                                            }
                                        } else {
                                            ttsController.pause()
                                        }
                                    }) {
                                        Icon(Icons.Outlined.RecordVoiceOver, contentDescription = "Read aloud")
                                    }
                                    IconButton(onClick = { showSearchSheet = true }) {
                                        Icon(Icons.Outlined.Search, contentDescription = "Search in book")
                                    }
                                }
                                IconButton(onClick = { showTocSheet = true }) {
                                    Icon(Icons.AutoMirrored.Outlined.FormatListBulleted, contentDescription = "Contents & bookmarks")
                                }
                                IconButton(onClick = { showSettingsSheet = true }) {
                                    Icon(Icons.Outlined.Tune, contentDescription = "Reader settings")
                                }
                            }
                        }
                    }

                    // Bottom progress bar + TTS bar
                    Column(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .navigationBarsPadding()
                    ) {
                        AnimatedVisibility(visible = showTtsBar && !isPdf) {
                            Surface(
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.96f),
                                shape = RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp),
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    IconButton(onClick = { ttsController.skipPrevious() }) {
                                        Icon(Icons.Outlined.SkipPrevious, contentDescription = "Previous sentence")
                                    }
                                    IconButton(onClick = {
                                        if (ttsState.isPlaying) ttsController.pause() else ttsController.play()
                                    }) {
                                        Icon(
                                            if (ttsState.isPlaying) Icons.Outlined.Pause else Icons.Outlined.PlayArrow,
                                            contentDescription = if (ttsState.isPlaying) "Pause" else "Play"
                                        )
                                    }
                                    IconButton(onClick = { ttsController.skipNext() }) {
                                        Icon(Icons.Outlined.SkipNext, contentDescription = "Next sentence")
                                    }
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text("${String.format("%.1f", ttsState.speed)}x", style = MaterialTheme.typography.labelSmall)
                                        TextButton(onClick = {
                                            val next = if (ttsState.speed >= 1.75f) 0.75f else ttsState.speed + 0.25f
                                            ttsController.setSpeed(next)
                                            viewModel.updateSettings { it.copy(ttsSpeed = next) }
                                        }) {
                                            Text("Speed")
                                        }
                                    }
                                }
                            }
                        }

                        AnimatedVisibility(visible = controlsVisible, enter = fadeIn(), exit = fadeOut()) {
                            Surface(
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.96f),
                                shadowElevation = 4.dp,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = "${progress.toInt()}% read",
                                            style = MaterialTheme.typography.labelMedium
                                        )
                                        if (isPdf) {
                                            val totalPages = state.publication.readingOrder.size.coerceAtLeast(1)
                                            val page = ((progress / 100f) * totalPages).toInt().coerceIn(1, totalPages)
                                            Text("Page $page of $totalPages", style = MaterialTheme.typography.labelSmall)
                                        }
                                    }
                                    if (isPdf) {
                                        Slider(
                                            value = (progress / 100f).coerceIn(0f, 1f),
                                            onValueChange = { frac ->
                                                val total = state.publication.readingOrder.size.coerceAtLeast(1)
                                                val idx = (frac * (total - 1)).toInt().coerceIn(0, total - 1)
                                                val link = state.publication.readingOrder.getOrNull(idx)
                                                if (link != null) {
                                                    navigator?.go(link)
                                                }
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Reader settings bottom sheet
                    if (showSettingsSheet) {
                        ModalBottomSheet(onDismissRequest = { showSettingsSheet = false }) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 20.dp)
                                    .padding(bottom = 28.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Text("Reading settings", style = MaterialTheme.typography.headlineSmall)

                                // Shared: Brightness + keep screen on
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Outlined.Brightness6, contentDescription = null)
                                    Spacer(Modifier.width(8.dp))
                                    Text("Brightness", style = MaterialTheme.typography.labelLarge, modifier = Modifier.width(84.dp))
                                    Slider(
                                        value = if (settings.brightness < 0f) 0.5f else settings.brightness,
                                        onValueChange = { b -> viewModel.updateSettings { it.copy(brightness = b) } },
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text("Keep screen on", style = MaterialTheme.typography.bodyMedium)
                                    Switch(
                                        checked = settings.keepScreenOn,
                                        onCheckedChange = { on -> viewModel.updateSettings { it.copy(keepScreenOn = on) } }
                                    )
                                }

                                HorizontalDivider()

                                if (!isPdf) {
                                    Text("Theme", style = MaterialTheme.typography.labelLarge)
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        EpubTheme.entries.forEach { t ->
                                            FilterChip(
                                                selected = settings.epubTheme == t,
                                                onClick = { viewModel.updateSettings { it.copy(epubTheme = t) } },
                                                label = { Text(t.name.lowercase().replaceFirstChar { it.uppercase() }) }
                                            )
                                        }
                                    }

                                    Text("Layout", style = MaterialTheme.typography.labelLarge)
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        ReaderScrollMode.entries.forEach { mode ->
                                            FilterChip(
                                                selected = settings.epubScrollMode == mode,
                                                onClick = { viewModel.updateSettings { it.copy(epubScrollMode = mode) } },
                                                label = { Text(if (mode == ReaderScrollMode.PAGINATED) "Paginated" else "Scroll") }
                                            )
                                        }
                                    }

                                    Text("Font", style = MaterialTheme.typography.labelLarge)
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        listOf("Inter", "Serif", "OpenDyslexic").forEach { font ->
                                            FilterChip(
                                                selected = settings.epubFontFamily == font,
                                                onClick = { viewModel.updateSettings { it.copy(epubFontFamily = font) } },
                                                label = { Text(font) }
                                            )
                                        }
                                    }

                                    Text("Font size (${(settings.epubFontSize * 100).toInt()}%)", style = MaterialTheme.typography.labelMedium)
                                    Slider(
                                        value = settings.epubFontSize.toFloat(),
                                        valueRange = 0.8f..1.8f,
                                        onValueChange = { v -> viewModel.updateSettings { it.copy(epubFontSize = v.toDouble()) } }
                                    )

                                    Text("Line spacing (${String.format("%.1f", settings.epubLineHeight)})", style = MaterialTheme.typography.labelMedium)
                                    Slider(
                                        value = settings.epubLineHeight.toFloat(),
                                        valueRange = 1.1f..2.2f,
                                        onValueChange = { v -> viewModel.updateSettings { it.copy(epubLineHeight = v.toDouble()) } }
                                    )

                                    Text("Margins", style = MaterialTheme.typography.labelMedium)
                                    Slider(
                                        value = settings.epubMargin.toFloat(),
                                        valueRange = 0.5f..2.0f,
                                        onValueChange = { v -> viewModel.updateSettings { it.copy(epubMargin = v.toDouble()) } }
                                    )
                                } else {
                                    Text("PDF layout", style = MaterialTheme.typography.labelLarge)
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        ReaderScrollMode.entries.forEach { mode ->
                                            FilterChip(
                                                selected = settings.pdfScrollMode == mode,
                                                onClick = { viewModel.updateSettings { it.copy(pdfScrollMode = mode) } },
                                                label = { Text(if (mode == ReaderScrollMode.PAGINATED) "Paginated" else "Continuous") }
                                            )
                                        }
                                    }
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text("Fit to width", style = MaterialTheme.typography.bodyMedium)
                                        Switch(
                                            checked = settings.pdfFitToWidth,
                                            onCheckedChange = { on -> viewModel.updateSettings { it.copy(pdfFitToWidth = on) } }
                                        )
                                    }
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text("Dim mode", style = MaterialTheme.typography.bodyMedium)
                                        Switch(
                                            checked = settings.pdfDimMode,
                                            onCheckedChange = { on -> viewModel.updateSettings { it.copy(pdfDimMode = on) } }
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // TOC / Bookmarks / Highlights sheet
                    if (showTocSheet) {
                        var selectedTab by remember { mutableIntStateOf(0) }
                        ModalBottomSheet(onDismissRequest = { showTocSheet = false }) {
                            Column(modifier = Modifier.fillMaxWidth().height(420.dp)) {
                                TabRow(selectedTabIndex = selectedTab) {
                                    Tab(selected = selectedTab == 0, onClick = { selectedTab = 0 }, text = { Text("Contents") })
                                    Tab(selected = selectedTab == 1, onClick = { selectedTab = 1 }, text = { Text("Bookmarks") })
                                    Tab(selected = selectedTab == 2, onClick = { selectedTab = 2 }, text = { Text("Notes") })
                                }
                                when (selectedTab) {
                                    0 -> LazyColumn(modifier = Modifier.fillMaxSize().padding(12.dp)) {
                                        items(state.toc) { link ->
                                            Text(
                                                text = link.title ?: "Untitled section",
                                                style = MaterialTheme.typography.bodyLarge,
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .clickable {
                                                        navigator?.go(link)
                                                        showTocSheet = false
                                                    }
                                                    .padding(vertical = 12.dp, horizontal = 8.dp)
                                            )
                                        }
                                    }
                                    1 -> LazyColumn(modifier = Modifier.fillMaxSize().padding(12.dp)) {
                                        if (bookmarks.isEmpty()) {
                                            item { Text("No bookmarks yet.", modifier = Modifier.padding(16.dp)) }
                                        }
                                        items(bookmarks, key = { it.id }) { bm ->
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .clickable {
                                                        val loc = runCatching { Locator.fromJSON(JSONObject(bm.locatorJson)) }.getOrNull()
                                                        if (loc != null) navigator?.go(loc)
                                                        showTocSheet = false
                                                    }
                                                    .padding(vertical = 8.dp, horizontal = 8.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Icon(Icons.Outlined.BookmarkBorder, contentDescription = null)
                                                Spacer(Modifier.width(10.dp))
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text(bm.title, style = MaterialTheme.typography.bodyMedium)
                                                    Text("${bm.progressPercent.toInt()}%", style = MaterialTheme.typography.labelSmall)
                                                }
                                                IconButton(onClick = { viewModel.deleteBookmark(bm.id) }) {
                                                    Icon(Icons.Outlined.DeleteOutline, contentDescription = "Delete bookmark")
                                                }
                                            }
                                        }
                                    }
                                    2 -> LazyColumn(modifier = Modifier.fillMaxSize().padding(12.dp)) {
                                        if (highlights.isEmpty()) {
                                            item { Text("No highlights or notes yet.", modifier = Modifier.padding(16.dp)) }
                                        }
                                        items(highlights, key = { it.id }) { hl ->
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .clickable {
                                                        val loc = runCatching { Locator.fromJSON(JSONObject(hl.locatorJson)) }.getOrNull()
                                                        if (loc != null) navigator?.go(loc)
                                                        showTocSheet = false
                                                    }
                                                    .padding(vertical = 8.dp, horizontal = 8.dp),
                                                verticalAlignment = Alignment.Top
                                            ) {
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text("\"${hl.selectedText}\"", style = MaterialTheme.typography.bodyMedium)
                                                    if (!hl.note.isNullOrBlank()) {
                                                        Text(hl.note, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.78f))
                                                    }
                                                }
                                                IconButton(onClick = { viewModel.deleteHighlight(hl.id) }) {
                                                    Icon(Icons.Outlined.DeleteOutline, contentDescription = "Delete note")
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // In-book search sheet
                    if (showSearchSheet) {
                        var query by remember { mutableStateOf("") }
                        ModalBottomSheet(onDismissRequest = { showSearchSheet = false }) {
                            Column(modifier = Modifier.fillMaxWidth().height(420.dp).padding(16.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedTextField(
                                        value = query,
                                        onValueChange = { query = it },
                                        placeholder = { Text("Search in this book") },
                                        singleLine = true,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Button(onClick = { viewModel.searchInBook(query) }) { Text("Find") }
                                }
                                Spacer(Modifier.height(10.dp))
                                if (isSearching) {
                                    CircularProgressIndicator(modifier = Modifier.align(Alignment.CenterHorizontally))
                                } else {
                                    LazyColumn {
                                        items(searchResults) { loc ->
                                            val snippet = listOfNotNull(
                                                loc.text.before, loc.text.highlight, loc.text.after
                                            ).joinToString("")
                                            Text(
                                                text = snippet.ifBlank { loc.title ?: "Match" },
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .clickable {
                                                        navigator?.go(loc)
                                                        showSearchSheet = false
                                                    }
                                                    .padding(vertical = 10.dp)
                                            )
                                            HorizontalDivider()
                                        }
                                    }
                                }
                            }
                        }
                    }

                    if (showNoteDialog) {
                        AlertDialog(
                            onDismissRequest = { showNoteDialog = false },
                            title = { Text("Save highlight / note") },
                            text = {
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedTextField(
                                        value = excerptText,
                                        onValueChange = { excerptText = it },
                                        label = { Text("Passage / quote") },
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                    OutlinedTextField(
                                        value = noteText,
                                        onValueChange = { noteText = it },
                                        label = { Text("Your note (optional)") },
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }
                            },
                            confirmButton = {
                                Button(onClick = {
                                    viewModel.addHighlight(excerptText, noteText)
                                    excerptText = ""
                                    noteText = ""
                                    showNoteDialog = false
                                }) { Text("Save") }
                            },
                            dismissButton = {
                                TextButton(onClick = { showNoteDialog = false }) { Text("Cancel") }
                            }
                        )
                    }
                }
            }
        }
    }

    private fun attachNavigatorFragment(state: ReaderLoadState.Ready, settings: ReaderSettings) {
        val existing = supportFragmentManager.findFragmentById(CONTAINER_VIEW_ID)
        if (existing != null) {
            navigator = existing as? Navigator
            return
        }

        val isPdf = state.publication.conformsTo(Publication.Profile.PDF)
        val fragment = if (isPdf) {
            val factory = PdfNavigatorFactory(
                publication = state.publication,
                pdfEngineProvider = PdfiumEngineProvider()
            )
            supportFragmentManager.fragmentFactory = factory.createFragmentFactory(
                initialLocator = state.initialLocator,
                initialPreferences = buildPdfPreferences(settings)
            )
            supportFragmentManager.fragmentFactory.instantiate(
                classLoader,
                PdfNavigatorFragment::class.java.name
            )
        } else {
            val factory = EpubNavigatorFactory(state.publication)
            supportFragmentManager.fragmentFactory = factory.createFragmentFactory(
                initialLocator = state.initialLocator,
                initialPreferences = buildEpubPreferences(settings)
            )
            supportFragmentManager.fragmentFactory.instantiate(
                classLoader,
                EpubNavigatorFragment::class.java.name
            )
        }

        supportFragmentManager.beginTransaction()
            .replace(CONTAINER_VIEW_ID, fragment)
            .commitNow()

        navigator = fragment as? Navigator
        navigator?.let { nav ->
            lifecycleScope.launch {
                nav.currentLocator.collectLatest { locator ->
                    viewModel.onLocatorChanged(locator)
                }
            }
        }
    }

    private fun buildEpubPreferences(settings: ReaderSettings): EpubPreferences {
        val theme = when (settings.epubTheme) {
            EpubTheme.LIGHT -> Theme.LIGHT
            EpubTheme.NIGHT -> Theme.DARK
            EpubTheme.SEPIA -> Theme.SEPIA
        }
        val font = when (settings.epubFontFamily) {
            "Serif" -> FontFamily.SERIF
            "OpenDyslexic" -> FontFamily.OPEN_DYSLEXIC
            else -> FontFamily.SANS_SERIF
        }
        return EpubPreferences(
            theme = theme,
            fontFamily = font,
            fontSize = settings.epubFontSize,
            lineHeight = settings.epubLineHeight,
            pageMargins = settings.epubMargin,
            scroll = settings.epubScrollMode == ReaderScrollMode.CONTINUOUS,
            publisherStyles = false
        )
    }

    private fun buildPdfPreferences(settings: ReaderSettings): PdfiumPreferences {
        val scroll = settings.pdfScrollMode == ReaderScrollMode.CONTINUOUS
        return PdfiumPreferences(
            fit = if (settings.pdfFitToWidth) Fit.WIDTH else Fit.CONTAIN,
            scroll = scroll,
            scrollAxis = if (scroll) Axis.VERTICAL else Axis.HORIZONTAL
        )
    }

    override fun onPause() {
        viewModel.syncOnExit()
        super.onPause()
    }

    override fun onDestroy() {
        ttsController.release()
        super.onDestroy()
    }
}
