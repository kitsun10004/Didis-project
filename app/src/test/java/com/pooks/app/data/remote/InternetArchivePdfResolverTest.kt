package com.pooks.app.data.remote

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class InternetArchivePdfResolverTest {

    @Test
    fun acceptsPublicDomainAndCreativeCommonsLicensesOnly() {
        assertTrue(InternetArchivePdfResolver.isOpenLicense(listOf("https://creativecommons.org/publicdomain/zero/1.0/")))
        assertTrue(InternetArchivePdfResolver.isOpenLicense(listOf("https://creativecommons.org/licenses/by/4.0/")))
        assertFalse(InternetArchivePdfResolver.isOpenLicense(listOf("https://example.org/rights/all-rights-reserved")))
        assertFalse(InternetArchivePdfResolver.isOpenLicense(null))
    }

    @Test
    fun selectsOnlyPublicPdfFiles() {
        val files = listOf(
            InternetArchiveFile("restricted.pdf", "Text PDF", true, "9000000"),
            InternetArchiveFile("cover.pdf", "PDF", false, "12000"),
            InternetArchiveFile("small_text.pdf", "Text PDF", false, "450000"),
            InternetArchiveFile("book_text.pdf", "Text PDF", false, "9200000"),
            InternetArchiveFile("scan.txt", "Text", false, "1000")
        )
        assertEquals("book_text.pdf", InternetArchivePdfResolver.selectPdf(files))
    }

    @Test
    fun selectsLargestTextPdfAndHandlesNumericOrStringSizes() {
        val files = listOf(
            InternetArchiveFile("large_scan.pdf", "PDF", false, 20_000_000L),
            InternetArchiveFile("text.pdf", "Text PDF", false, "1200000"),
            InternetArchiveFile("cover.pdf", "PDF", false, "5000")
        )
        assertEquals("text.pdf", InternetArchivePdfResolver.selectPdf(files))
    }

    @Test
    fun buildsEncodedDownloadUrlAndRejectsUnsafePaths() {
        assertEquals(
            "https://archive.org/download/sample-book/Book%20Scan.pdf",
            InternetArchivePdfResolver.buildDownloadUrl("sample-book", "Book Scan.pdf")
        )
        assertNull(InternetArchivePdfResolver.buildDownloadUrl("../bad", "book.pdf"))
        assertNull(InternetArchivePdfResolver.buildDownloadUrl("sample-book", "../secret.pdf"))
    }
}
