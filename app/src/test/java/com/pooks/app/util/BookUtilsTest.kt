package com.pooks.app.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BookUtilsTest {

    @Test
    fun `normalizeForMatch strips punctuation articles and parentheticals`() {
        assertEquals("pride and prejudice", BookUtils.normalizeForMatch("The Pride and Prejudice (Annotated Edition)"))
        assertEquals("", BookUtils.normalizeForMatch("   "))
    }

    @Test
    fun `normalizeLanguage maps regional tags to two-letter codes`() {
        assertEquals("en", BookUtils.normalizeLanguage("en-US"))
        assertEquals("fr", BookUtils.normalizeLanguage("FR_ca"))
        assertEquals("", BookUtils.normalizeLanguage(null))
    }

    @Test
    fun `matchesReliably requires title author and compatible language`() {
        assertTrue(
            BookUtils.matchesReliably(
                targetTitle = "Pride and Prejudice",
                targetAuthor = "Jane Austen",
                targetLanguage = "en",
                candidateTitle = "Pride and Prejudice (Illustrated)",
                candidateAuthor = "Austen, Jane",
                candidateLanguage = "en-GB"
            )
        )
        assertFalse(
            BookUtils.matchesReliably(
                targetTitle = "Pride and Prejudice",
                targetAuthor = "Jane Austen",
                targetLanguage = "en",
                candidateTitle = "Pride and Prejudice",
                candidateAuthor = "Jane Austen",
                candidateLanguage = "fr"
            )
        )
        assertFalse(
            BookUtils.matchesReliably(
                targetTitle = "Pride and Prejudice",
                targetAuthor = "Jane Austen",
                targetLanguage = "en",
                candidateTitle = "Pride and Prejudice",
                candidateAuthor = "Someone Else",
                candidateLanguage = "en"
            )
        )
    }

    @Test
    fun `formatBytes formats bytes kilobytes megabytes and gigabytes`() {
        assertEquals("512 B", BookUtils.formatBytes(512L))
        assertEquals("1.5 KB", BookUtils.formatBytes(1536L))
        assertEquals("2.0 MB", BookUtils.formatBytes(2L * 1024L * 1024L))
        assertEquals("1.50 GB", BookUtils.formatBytes((1.5 * 1024 * 1024 * 1024).toLong()))
    }

    @Test
    fun `sanitizeFileName replaces unsafe characters and caps length`() {
        assertEquals("my_book__2027_.epub", BookUtils.sanitizeFileName("my book (2027).epub"))
        assertEquals(80, BookUtils.sanitizeFileName("a".repeat(120)).length)
    }

    @Test
    fun `formatAnnotationsMarkdown returns empty string when nothing saved`() {
        assertEquals("", BookUtils.formatAnnotationsMarkdown(emptyMap(), emptyList(), emptyList()))
    }

    @Test
    fun `formatAnnotationsMarkdown formats bookmarks and highlights by book`() {
        val md = BookUtils.formatAnnotationsMarkdown(
            booksById = mapOf("b1" to ("Dune" to "Frank Herbert")),
            bookmarks = listOf(Triple("b1", "Chapter 2", 24.6f)),
            highlights = listOf(Triple("b1", "Fear is the mind-killer.", "Great quote"))
        )
        assertTrue(md.contains("# Pooks Reading Notes"))
        assertTrue(md.contains("## Dune — Frank Herbert"))
        assertTrue(md.contains("- Chapter 2 (24%)"))
        assertTrue(md.contains("> Fear is the mind-killer."))
        assertTrue(md.contains("  - Note: Great quote"))
    }
}
