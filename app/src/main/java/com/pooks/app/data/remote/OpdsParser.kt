package com.pooks.app.data.remote

import android.util.Xml
import com.pooks.app.data.model.BookFormat
import com.pooks.app.data.model.BookSource
import com.pooks.app.data.model.DownloadOption
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.xmlpull.v1.XmlPullParser
import java.io.StringReader

/**
 * Fetches Standard Ebooks public OPDS feed entries safely using Android's built-in XmlPullParser.
 * Uses the public new-releases feed by default; supports full OPDS URL if configured.
 */
class StandardEbooksClient(private val okHttpClient: OkHttpClient) {
    companion object {
        const val PUBLIC_NEW_RELEASES_OPDS = "https://standardebooks.org/feeds/opds/new-releases"
        const val FULL_OPDS_URL = "https://standardebooks.org/feeds/opds"
    }

    @Volatile
    private var cachedEntries: List<DownloadOption>? = null
    @Volatile
    private var cacheTimeMs: Long = 0L

    suspend fun fetchCatalog(feedUrl: String = PUBLIC_NEW_RELEASES_OPDS): List<DownloadOption> =
        withContext(Dispatchers.IO) {
            val now = System.currentTimeMillis()
            val existing = cachedEntries
            if (existing != null && now - cacheTimeMs < 6 * 60 * 60 * 1000L) {
                return@withContext existing
            }
            val request = Request.Builder()
                .url(feedUrl)
                .header("Accept", "application/atom+xml,application/xml;q=0.9,*/*;q=0.8")
                .build()
            try {
                okHttpClient.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) return@withContext emptyList()
                    val xml = response.body?.string().orEmpty()
                    if (xml.isBlank()) return@withContext emptyList()
                    val parsed = parseOpdsAtom(xml)
                    if (parsed.isNotEmpty()) {
                        cachedEntries = parsed
                        cacheTimeMs = now
                    }
                    parsed
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                existing ?: emptyList()
            }
        }

    internal fun parseOpdsAtom(xml: String): List<DownloadOption> {
        val results = mutableListOf<DownloadOption>()
        try {
            val parser = Xml.newPullParser()
            parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
            parser.setInput(StringReader(xml))

            var eventType = parser.eventType
            var inEntry = false
            var title = ""
            var author = ""
            var language: String? = "en"
            var epubUrl: String? = null
            var id = ""
            var currentTag = ""

            while (eventType != XmlPullParser.END_DOCUMENT) {
                when (eventType) {
                    XmlPullParser.START_TAG -> {
                        currentTag = parser.name.orEmpty().lowercase()
                        when (currentTag) {
                            "entry" -> {
                                inEntry = true
                                title = ""
                                author = ""
                                language = "en"
                                epubUrl = null
                                id = ""
                            }
                            "link" -> if (inEntry) {
                                val rel = parser.getAttributeValue(null, "rel").orEmpty()
                                val type = parser.getAttributeValue(null, "type").orEmpty()
                                val href = parser.getAttributeValue(null, "href").orEmpty()
                                if (rel.contains("acquisition") && type.contains("epub") && href.isNotBlank()) {
                                    epubUrl = if (href.startsWith("http")) href
                                    else "https://standardebooks.org$href"
                                }
                            }
                        }
                    }
                    XmlPullParser.TEXT -> if (inEntry) {
                        val text = parser.text?.trim().orEmpty()
                        if (text.isNotEmpty()) {
                            when (currentTag) {
                                "title" -> if (title.isEmpty()) title = text
                                "name" -> author = if (author.isEmpty()) text else "$author, $text"
                                "id" -> if (id.isEmpty()) id = text
                                "dc:language", "dcterms:language" -> language = text
                            }
                        }
                    }
                    XmlPullParser.END_TAG -> {
                        val name = parser.name.orEmpty().lowercase()
                        if (name == "entry" && inEntry) {
                            val url = epubUrl
                            if (!url.isNullOrBlank() && title.isNotBlank() && url.startsWith("https://")) {
                                results.add(
                                    DownloadOption(
                                        id = "se_${id.hashCode()}",
                                        source = BookSource.STANDARD_EBOOKS,
                                        format = BookFormat.EPUB,
                                        downloadUrl = url,
                                        title = title,
                                        author = author.ifBlank { "Unknown" },
                                        language = language
                                    )
                                )
                            }
                            inEntry = false
                        }
                        currentTag = ""
                    }
                }
                eventType = parser.next()
            }
        } catch (_: Exception) {
            // Return whatever valid entries were parsed
        }
        return results
    }
}
