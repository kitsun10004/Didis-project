package com.pooks.app.data.repository

import com.pooks.app.data.model.BookFormat
import com.pooks.app.data.model.BookSource
import com.pooks.app.data.model.DownloadOption
import com.pooks.app.data.model.GutenbergEntryEntity
import com.pooks.app.data.remote.GutendexApi
import com.pooks.app.data.remote.GutendexBook
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import java.util.concurrent.ConcurrentHashMap

/**
 * Project Gutenberg catalogue client.
 *
 * Gutendex supplies searchable catalogue metadata; downloadable publication files
 * are resolved to Project Gutenberg URLs and are opened locally by Readium.
 */
class GutenbergCatalogRepository(
    private val gutendexApi: GutendexApi
) {
    companion object {
        private const val MAX_PAGE_SIZE = 32
        private const val SEARCH_CACHE_TTL_MS = 5 * 60 * 1000L

    }

    private data class CachedSearch(val createdAt: Long, val entries: List<GutenbergEntryEntity>)
    private val searchCache = ConcurrentHashMap<String, CachedSearch>()

    suspend fun search(
        query: String? = null,
        page: Int = 0,
        pageSize: Int = 32,
        topic: String? = null,
        sort: String = "popular",
        languages: String? = null
    ): List<GutenbergEntryEntity> = withContext(Dispatchers.IO) {
        val requestedSize = pageSize.coerceIn(1, MAX_PAGE_SIZE)
        val safePage = page.coerceAtLeast(0)
        val cacheKey = listOf(query?.trim().orEmpty(), topic?.trim().orEmpty(), languages.orEmpty(), sort, safePage, requestedSize).joinToString("|")
        val now = System.currentTimeMillis()
        searchCache[cacheKey]?.let { cached ->
            if (now - cached.createdAt < SEARCH_CACHE_TTL_MS) return@withContext cached.entries
            searchCache.remove(cacheKey, cached)
        }
        val offset = safePage * requestedSize
        val apiPage = (offset / MAX_PAGE_SIZE) + 1
        val offsetWithinPage = offset % MAX_PAGE_SIZE
        val searchTerm = query?.trim()?.takeIf { it.isNotEmpty() }
        val topicTerm = topic?.trim()?.takeIf { it.isNotEmpty() }

        // Bound the complete Gutendex request, including optional pagination.
        // This leaves time for the secondary catalogue to respond instead of letting
        // one stalled primary request consume the screen's entire loading budget.
        val entries = withTimeout(7_000L) {
            val firstPage = gutendexApi.getBooks(
                search = searchTerm,
                topic = topicTerm,
                languages = languages,
                sort = sort,
                page = apiPage
            )
            val matches = firstPage.results.drop(offsetWithinPage).toMutableList()
            if (matches.size < requestedSize && firstPage.next != null) {
                val nextPage = gutendexApi.getBooks(
                    search = searchTerm,
                    topic = topicTerm,
                    languages = languages,
                    sort = sort,
                    page = apiPage + 1
                )
                matches.addAll(nextPage.results)
            }
            matches.take(requestedSize).map(::toEntry)
        }
        searchCache[cacheKey] = CachedSearch(now, entries)
        // Keep the in-memory cache bounded on low-memory devices.
        if (searchCache.size > 80) {
            val oldestKey = searchCache.entries.minByOrNull { it.value.createdAt }?.key
            if (oldestKey != null) searchCache.remove(oldestKey)
        }
        entries
    }

    suspend fun getBook(gutenbergId: Int): GutendexBook? =
        withContext(Dispatchers.IO) {
            cancellableRunCatching { gutendexApi.getBook(gutenbergId) }.getOrNull()
        }

    suspend fun findMatchingDownloads(title: String, language: String?): List<DownloadOption> =
        withContext(Dispatchers.IO) {
            val cleanTitle = title.trim()
            if (cleanTitle.isEmpty()) return@withContext emptyList()
            val response = gutendexApi.getBooks(
                search = cleanTitle,
                languages = language?.takeIf { it.length == 2 },
                page = 1
            )
            response.results.flatMap(::downloadOptions)
        }

    fun downloadOptions(book: GutendexBook): List<DownloadOption> {
        fun validGutenbergUrl(value: String?): String? {
            val url = value?.trim().orEmpty()
            if (url.isEmpty()) return null
            val uri = runCatching { java.net.URI(url) }.getOrNull() ?: return null
            if (uri.scheme != "https" || uri.host !in setOf("www.gutenberg.org", "gutenberg.org")) return null
            return url
        }

        val epubUrl = validGutenbergUrl(
            book.formats.entries.firstOrNull { it.key.startsWith("application/epub+zip") }?.value
        )
        val pdfUrl = validGutenbergUrl(
            book.formats.entries.firstOrNull { it.key.startsWith("application/pdf") }?.value
        )
        val author = book.authors.joinToString(", ") { it.name }.ifBlank { "Unknown" }
        val language = book.languages.firstOrNull()

        return buildList {
            if (epubUrl != null) {
                add(
                    DownloadOption(
                        id = "pg_${book.id}_epub",
                        source = BookSource.GUTENBERG,
                        format = BookFormat.EPUB,
                        downloadUrl = epubUrl,
                        title = book.title,
                        author = author,
                        language = language
                    )
                )
            }
            if (pdfUrl != null) {
                add(
                    DownloadOption(
                        id = "pg_${book.id}_pdf",
                        source = BookSource.GUTENBERG,
                        format = BookFormat.PDF,
                        downloadUrl = pdfUrl,
                        title = book.title,
                        author = author,
                        language = language
                    )
                )
            }
        }
    }

    suspend fun ensureCatalogFresh(forceRefresh: Boolean = false): Result<Int> =
        withContext(Dispatchers.IO) {
            cancellableRunCatching { gutendexApi.getBooks(page = 1).count }
        }

    suspend fun getCatalogCount(): Int = withContext(Dispatchers.IO) {
        cancellableRunCatching { gutendexApi.getBooks(page = 1).count }.getOrDefault(0)
    }

    fun toEntry(book: GutendexBook): GutenbergEntryEntity = GutenbergEntryEntity(
        gutenbergId = book.id,
        title = book.title,
        authors = book.authors.joinToString(", ") { it.name }.ifBlank { "Unknown" },
        language = book.languages.firstOrNull() ?: "en",
        subjects = book.subjects.joinToString("; "),
        bookshelves = book.bookshelves.joinToString("; "),
        issuedDate = null
    )

    fun coverUrl(book: GutendexBook): String? =
        book.formats["image/jpeg"]
            ?: "https://www.gutenberg.org/cache/epub/${book.id}/pg${book.id}.cover.medium.jpg"

    fun description(book: GutendexBook): String? =
        book.summaries.firstOrNull()?.takeIf { it.isNotBlank() }
}


private suspend fun <T> cancellableRunCatching(block: suspend () -> T): Result<T> =
    try {
        Result.success(block())
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (error: Exception) {
        Result.failure(error)
    }
