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
            InternetArchiveFile("restricted.pdf", "Text PDF", true),
            InternetArchiveFile("scan.txt", "Text", false),
            InternetArchiveFile("book.pdf", "Text PDF", false)
        )
        assertEquals("book.pdf", InternetArchivePdfResolver.selectPdf(files))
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
