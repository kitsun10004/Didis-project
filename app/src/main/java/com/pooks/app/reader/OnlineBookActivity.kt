package com.pooks.app.reader

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.MoreHoriz
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.pooks.app.PooksApp
import com.pooks.app.data.model.ThemeMode
import com.pooks.app.ui.theme.PooksTheme
import androidx.webkit.WebSettingsCompat
import androidx.webkit.WebViewFeature
import kotlin.math.roundToInt

/**
 * Online Gutenberg reading in an app-owned WebView, separate from the offline Readium reader.
 * Uses the same Pooks theme and draggable floating control pattern as the offline reader.
 */
class OnlineBookActivity : ComponentActivity() {
    private var webView: WebView? = null

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val bookId = intent.getStringExtra(EXTRA_BOOK_ID)
            ?.removePrefix("pg_")?.toIntOrNull()
        val title = intent.getStringExtra(EXTRA_TITLE).orEmpty()
        if (bookId == null || bookId <= 0) {
            finish()
            return
        }
        val startUrl = "https://www.gutenberg.org/cache/epub/$bookId/pg$bookId-images.html"
        val app = application as PooksApp

        setContent {
            val prefs by app.container.settingsDataStore.preferences.collectAsState(
                initial = com.pooks.app.data.model.AppPreferences()
            )
            val useDarkWebTheme = when (prefs.themeMode) {
                ThemeMode.LIGHT -> false
                ThemeMode.NIGHT -> true
                ThemeMode.SYSTEM -> isSystemInDarkTheme()
            }
            PooksTheme(themeMode = prefs.themeMode, reduceAnimationsPref = prefs.reduceAnimations) {
                var progress by remember { mutableIntStateOf(0) }
                var pageTitle by remember { mutableStateOf(title) }
                var canGoBack by remember { mutableStateOf(false) }
                var canGoForward by remember { mutableStateOf(false) }
                var loadError by remember { mutableStateOf<String?>(null) }
                var menuExpanded by remember { mutableStateOf(false) }
                var controlsVisible by remember { mutableStateOf(true) }
                var menuOffsetX by remember { mutableFloatStateOf(0f) }
                var menuOffsetY by remember { mutableFloatStateOf(0f) }
                val timeoutHandler = remember { Handler(Looper.getMainLooper()) }
                val timeoutRunnable = remember {
                    Runnable {
                        loadError = "This page is taking too long to load. Check your connection and retry."
                        progress = 0
                    }
                }
                DisposableEffect(Unit) {
                    onDispose { timeoutHandler.removeCallbacks(timeoutRunnable) }
                }

                BackHandler {
                    if (webView?.canGoBack() == true) {
                        webView?.goBack()
                    } else {
                        finish()
                    }
                }

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.background)
                ) {
                    Column(Modifier.fillMaxSize()) {
                        if (controlsVisible) {
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.97f),
                                shadowElevation = 3.dp
                            ) {
                                Column {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .statusBarsPadding()
                                            .padding(horizontal = 8.dp, vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        IconButton(
                                            onClick = {
                                                if (webView?.canGoBack() == true) webView?.goBack() else finish()
                                            }
                                        ) {
                                            Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back")
                                        }
                                        Column(Modifier.weight(1f)) {
                                            Text(
                                                text = pageTitle.ifBlank { "Read online" },
                                                style = MaterialTheme.typography.titleMedium,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = "Project Gutenberg",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        IconButton(onClick = { webView?.reload() }) {
                                            Icon(Icons.Outlined.Refresh, contentDescription = "Reload page")
                                        }
                                    }
                                    if (progress in 1..99 && loadError == null) {
                                        LinearProgressIndicator(
                                            progress = { progress / 100f },
                                            modifier = Modifier.fillMaxWidth().height(2.dp)
                                        )
                                    }
                                }
                            }
                        }

                        AndroidView(
                            modifier = Modifier.weight(1f),
                            factory = { context ->
                                WebView(context).apply {
                                    webView = this
                                    settings.javaScriptEnabled = false
                                    settings.domStorageEnabled = false
                                    settings.allowFileAccess = false
                                    settings.allowContentAccess = false
                                    settings.setSupportMultipleWindows(false)
                                    if (WebViewFeature.isFeatureSupported(WebViewFeature.ALGORITHMIC_DARKENING)) {
                                        WebSettingsCompat.setAlgorithmicDarkeningAllowed(
                                            settings,
                                            useDarkWebTheme
                                        )
                                    }
                                    webViewClient = object : WebViewClient() {
                                        override fun shouldOverrideUrlLoading(
                                            view: WebView,
                                            request: WebResourceRequest
                                        ): Boolean = !isAllowed(request.url)

                                        override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                                            loadError = null
                                            progress = 0
                                            canGoBack = view?.canGoBack() == true
                                            canGoForward = view?.canGoForward() == true
                                            timeoutHandler.removeCallbacks(timeoutRunnable)
                                            timeoutHandler.postDelayed(timeoutRunnable, PAGE_TIMEOUT_MS)
                                        }

                                        override fun onPageFinished(view: WebView?, url: String?) {
                                            timeoutHandler.removeCallbacks(timeoutRunnable)
                                            progress = 100
                                            canGoBack = view?.canGoBack() == true
                                            canGoForward = view?.canGoForward() == true
                                        }

                                        override fun onReceivedError(
                                            view: WebView?, request: WebResourceRequest?, error: WebResourceError?
                                        ) {
                                            if (request?.isForMainFrame == true) {
                                                timeoutHandler.removeCallbacks(timeoutRunnable)
                                                loadError = "Couldn't load this Gutenberg page. Check your connection and retry."
                                                progress = 0
                                            }
                                        }

                                        override fun onReceivedHttpError(
                                            view: WebView?, request: WebResourceRequest?,
                                            errorResponse: android.webkit.WebResourceResponse?
                                        ) {
                                            if (request?.isForMainFrame == true) {
                                                timeoutHandler.removeCallbacks(timeoutRunnable)
                                                loadError = "Gutenberg returned an HTTP error. Please retry later."
                                                progress = 0
                                            }
                                        }
                                    }
                                    webChromeClient = object : WebChromeClient() {
                                        override fun onProgressChanged(view: WebView?, newProgress: Int) {
                                            if (loadError == null) progress = newProgress
                                        }

                                        override fun onReceivedTitle(view: WebView?, titleValue: String?) {
                                            if (!titleValue.isNullOrBlank()) pageTitle = titleValue
                                        }
                                    }
                                    loadUrl(startUrl)
                                }
                            },
                            update = {
                                webView = it
                                canGoBack = it.canGoBack()
                                canGoForward = it.canGoForward()
                            }
                        )
                    }

                    loadError?.let { message ->
                        Surface(
                            modifier = Modifier
                                .align(Alignment.TopCenter)
                                .padding(16.dp),
                            color = MaterialTheme.colorScheme.errorContainer,
                            contentColor = MaterialTheme.colorScheme.onErrorContainer,
                            shape = RoundedCornerShape(18.dp),
                            shadowElevation = 5.dp
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(message, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
                                TextButton(onClick = {
                                    loadError = null
                                    progress = 0
                                    webView?.reload()
                                }) { Text("Retry") }
                            }
                        }
                    }

                    // Same draggable floating control used by the offline reader.
                    BoxWithConstraints(
                        modifier = Modifier
                            .fillMaxSize()
                            .navigationBarsPadding()
                    ) {
                        val density = androidx.compose.ui.platform.LocalDensity.current
                        val maxDragX = with(density) { (maxWidth - 56.dp).toPx().coerceAtLeast(0f) }
                        val maxDragY = with(density) { (maxHeight - 56.dp).toPx().coerceAtLeast(0f) }
                        Column(
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .offset { IntOffset(menuOffsetX.roundToInt(), menuOffsetY.roundToInt()) }
                                .padding(end = 14.dp, bottom = 18.dp),
                            horizontalAlignment = Alignment.End
                        ) {
                            DropdownMenu(
                                expanded = menuExpanded,
                                onDismissRequest = { menuExpanded = false }
                            ) {
                                DropdownMenuItem(
                                    text = { Text("Back to bookshelf") },
                                    leadingIcon = { Icon(Icons.Outlined.Home, contentDescription = null) },
                                    onClick = { menuExpanded = false; finish() }
                                )
                                DropdownMenuItem(
                                    text = { Text("Back") },
                                    leadingIcon = { Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = null) },
                                    enabled = canGoBack,
                                    onClick = { menuExpanded = false; webView?.goBack() }
                                )
                                DropdownMenuItem(
                                    text = { Text("Forward") },
                                    leadingIcon = { Icon(Icons.AutoMirrored.Outlined.ArrowForward, contentDescription = null) },
                                    enabled = canGoForward,
                                    onClick = { menuExpanded = false; webView?.goForward() }
                                )
                                DropdownMenuItem(
                                    text = { Text("Reload page") },
                                    leadingIcon = { Icon(Icons.Outlined.Refresh, contentDescription = null) },
                                    onClick = { menuExpanded = false; webView?.reload() }
                                )
                                DropdownMenuItem(
                                    text = { Text(if (controlsVisible) "Hide page controls" else "Show page controls") },
                                    onClick = { menuExpanded = false; controlsVisible = !controlsVisible }
                                )
                            }
                            Surface(
                                modifier = Modifier
                                    .size(52.dp)
                                    .pointerInput(maxDragX, maxDragY) {
                                        detectDragGesturesAfterLongPress(
                                            onDrag = { change, dragAmount ->
                                                change.consume()
                                                menuOffsetX = (menuOffsetX + dragAmount.x).coerceIn(-maxDragX, 0f)
                                                menuOffsetY = (menuOffsetY + dragAmount.y).coerceIn(-maxDragY, 0f)
                                            }
                                        )
                                    }
                                    .clickable { menuExpanded = !menuExpanded }
                                    .testTag("online_reader_floating_menu"),
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.96f),
                                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                shadowElevation = 8.dp
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        Icons.Outlined.MoreHoriz,
                                        contentDescription = "Page menu. Hold and drag to move.",
                                        modifier = Modifier.size(28.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    private fun isAllowed(uri: Uri): Boolean =
        uri.scheme == "https" && uri.host in setOf("www.gutenberg.org", "gutenberg.org")

    override fun onDestroy() {
        webView?.apply {
            stopLoading()
            loadUrl("about:blank")
            removeAllViews()
            destroy()
        }
        webView = null
        super.onDestroy()
    }

    companion object {
        private const val PAGE_TIMEOUT_MS = 30_000L
        private const val EXTRA_BOOK_ID = "book_id"
        private const val EXTRA_TITLE = "book_title"

        fun createIntent(context: android.content.Context, bookId: String, title: String) =
            android.content.Intent(context, OnlineBookActivity::class.java)
                .putExtra(EXTRA_BOOK_ID, bookId)
                .putExtra(EXTRA_TITLE, title)
    }
}
