package com.pooks.app.reader

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.net.Uri
import android.os.Bundle
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.weight
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView

/**
 * Online Gutenberg reading in an app-owned WebView, separate from the offline Readium reader.
 * Navigation is restricted to Project Gutenberg to prevent arbitrary sites being embedded.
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
        val startUrl = "https://www.gutenberg.org/ebooks/$bookId.html.images"

        setContent {
            var progress by remember { mutableIntStateOf(0) }
            var pageTitle by remember { mutableStateOf(title) }
            var canGoBack by remember { mutableStateOf(false) }
            BackHandler(enabled = canGoBack) {
                webView?.goBack()
                canGoBack = webView?.canGoBack() == true
            }
            MaterialTheme {
                Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    Column(Modifier.fillMaxSize()) {
                        TextButton(
                            onClick = {
                                if (webView?.canGoBack() == true) webView?.goBack() else finish()
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) { Text("‹  Back to Pooks") }
                        Text(
                            text = pageTitle.ifBlank { "Read online" },
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
                        )
                        if (progress in 1..99) {
                            LinearProgressIndicator(
                                progress = { progress / 100f },
                                modifier = Modifier.fillMaxWidth().height(2.dp)
                            )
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
                                    webViewClient = object : WebViewClient() {
                                        override fun shouldOverrideUrlLoading(
                                            view: WebView,
                                            request: WebResourceRequest
                                        ): Boolean {
                                            val uri = request.url
                                            return !isAllowed(uri)
                                        }
                                        override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                                            canGoBack = view?.canGoBack() == true
                                        }
                                        override fun onPageFinished(view: WebView?, url: String?) {
                                            canGoBack = view?.canGoBack() == true
                                        }
                                    }
                                    webChromeClient = object : WebChromeClient() {
                                        override fun onProgressChanged(view: WebView?, newProgress: Int) {
                                            progress = newProgress
                                        }
                                        override fun onReceivedTitle(view: WebView?, titleValue: String?) {
                                            if (!titleValue.isNullOrBlank()) pageTitle = titleValue
                                        }
                                    }
                                    loadUrl(startUrl)
                                }
                            },
                            update = { webView = it }
                        )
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
        private const val EXTRA_BOOK_ID = "book_id"
        private const val EXTRA_TITLE = "book_title"

        fun createIntent(context: android.content.Context, bookId: String, title: String) =
            android.content.Intent(context, OnlineBookActivity::class.java)
                .putExtra(EXTRA_BOOK_ID, bookId)
                .putExtra(EXTRA_TITLE, title)
    }
}
