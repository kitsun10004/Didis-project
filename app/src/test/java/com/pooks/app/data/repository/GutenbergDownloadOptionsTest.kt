package com.pooks.app.data.repository

import com.pooks.app.data.model.BookFormat
import com.pooks.app.data.remote.GutendexApi
import com.pooks.app.data.remote.GutendexBook
import com.pooks.app.data.remote.GutendexResponse
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.Test

class GutenbergDownloadOptionsTest {

    private val repository = GutenbergCatalogRepository(object : GutendexApi {
        override suspend fun getBooks(
            search: String?,
            topic: String?,
            languages: String?,
            sort: String,
            page: Int
        ) = GutendexResponse()

        override suspend fun getBook(id: Int) = GutendexBook(id = id)
    })

    @Test
    fun missingFormatUrlsDoNotCreateDownloadOptions() {
        val options = repository.downloadOptions(GutendexBook(id = 42, title = "Sample"))
        assertTrue(options.isEmpty())
    }

    @Test
    fun onlyAdvertisedOfficialHttpsFormatsAreReturned() {
        val book = GutendexBook(
            id = 42,
            title = "Sample",
            formats = mapOf(
                "application/epub+zip" to "https://www.gutenberg.org/files/42/42-0.epub",
                "application/pdf" to "https://gutenberg.org/files/42/42-pdf.pdf",
                "text/html" to "https://example.org/42.html"
            )
        )

        val options = repository.downloadOptions(book)

        assertEquals(2, options.size)
        assertEquals(setOf(BookFormat.EPUB, BookFormat.PDF), options.map { it.format }.toSet())
        assertTrue(options.all { it.downloadUrl.startsWith("https://") })
    }

    @Test
    fun rejectsUntrustedOrInsecureFormatUrls() {
        val book = GutendexBook(
            id = 42,
            formats = mapOf(
                "application/epub+zip" to "https://not-gutenberg.org/book.epub",
                "application/pdf" to "http://www.gutenberg.org/book.pdf"
            )
        )

        assertTrue(repository.downloadOptions(book).isEmpty())
    }
}
