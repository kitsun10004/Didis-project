package com.pooks.app.util

import android.graphics.Bitmap
import android.os.StatFs
import androidx.palette.graphics.Palette
import java.io.File
import java.io.FileInputStream
import java.security.MessageDigest
import java.util.Locale

object BookUtils {

    fun computeSha256(file: File): String? {
        return try {
            val digest = MessageDigest.getInstance("SHA-256")
            FileInputStream(file).use { input ->
                val buffer = ByteArray(16 * 1024)
                var read = input.read(buffer)
                while (read != -1) {
                    digest.update(buffer, 0, read)
                    read = input.read(buffer)
                }
            }
            digest.digest().joinToString("") { "%02x".format(it) }
        } catch (_: Exception) {
            null
        }
    }

    fun extractDominantColor(bitmap: Bitmap): Int? {
        return try {
            val palette = Palette.from(bitmap).maximumColorCount(12).generate()
            palette.getMutedColor(
                palette.getDominantColor(
                    palette.getDarkMutedColor(0)
                )
            ).takeIf { it != 0 }
        } catch (_: Exception) {
            null
        }
    }

    fun hasEnoughFreeSpace(targetDir: File, requiredBytes: Long = 50L * 1024L * 1024L): Boolean {
        return try {
            if (!targetDir.exists()) targetDir.mkdirs()
            val stat = StatFs(targetDir.path)
            stat.availableBytes >= requiredBytes
        } catch (_: Exception) {
            true
        }
    }

    fun getAvailableBytes(targetDir: File): Long {
        return try {
            if (!targetDir.exists()) targetDir.mkdirs()
            StatFs(targetDir.path).availableBytes
        } catch (_: Exception) {
            0L
        }
    }

    fun normalizeForMatch(value: String?): String {
        if (value.isNullOrBlank()) return ""
        return value
            .lowercase(Locale.US)
            .replace(Regex("\\([^)]*\\)"), " ")
            .replace(Regex("[^a-z0-9\\s]"), " ")
            .replace(Regex("\\b(the|a|an|by|edition|unabridged|annotated)\\b"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
    }

    fun normalizeLanguage(lang: String?): String {
        if (lang.isNullOrBlank()) return ""
        val clean = lang.trim().lowercase(Locale.US)
        return when {
            clean.startsWith("en") -> "en"
            clean.startsWith("fr") -> "fr"
            clean.startsWith("de") -> "de"
            clean.startsWith("es") -> "es"
            clean.startsWith("it") -> "it"
            clean.startsWith("pt") -> "pt"
            clean.startsWith("ru") -> "ru"
            clean.startsWith("zh") -> "zh"
            clean.startsWith("ja") -> "ja"
            clean.length >= 2 -> clean.substring(0, 2)
            else -> clean
        }
    }

    /**
     * Strict matching rule: offer an in-app download only when title, author, and language
     * match reliably.
     */
    fun matchesReliably(
        targetTitle: String,
        targetAuthor: String,
        targetLanguage: String?,
        candidateTitle: String,
        candidateAuthor: String,
        candidateLanguage: String?
    ): Boolean {
        val normTargetTitle = normalizeForMatch(targetTitle)
        val normCandidateTitle = normalizeForMatch(candidateTitle)
        if (normTargetTitle.isEmpty() || normCandidateTitle.isEmpty()) return false

        val titleMatches = normTargetTitle == normCandidateTitle ||
            (normTargetTitle.length >= 6 && normCandidateTitle.startsWith(normTargetTitle)) ||
            (normCandidateTitle.length >= 6 && normTargetTitle.startsWith(normCandidateTitle))
        if (!titleMatches) return false

        val targetAuthorTokens = normalizeForMatch(targetAuthor).split(" ").filter { it.length > 2 }
        val candidateAuthorNorm = normalizeForMatch(candidateAuthor)
        if (targetAuthorTokens.isEmpty() || candidateAuthorNorm.isEmpty()) return false
        val authorLastName = targetAuthorTokens.last()
        if (!candidateAuthorNorm.contains(authorLastName)) return false

        val normTargetLang = normalizeLanguage(targetLanguage)
        val normCandLang = normalizeLanguage(candidateLanguage)
        if (normTargetLang.isNotEmpty() && normCandLang.isNotEmpty() && normTargetLang != normCandLang) {
            return false
        }
        return true
    }

    fun formatBytes(bytes: Long): String {
        if (bytes < 1024L) return "$bytes B"
        val kb = bytes / 1024.0
        if (kb < 1024.0) return String.format(Locale.US, "%.1f KB", kb)
        val mb = kb / 1024.0
        if (mb < 1024.0) return String.format(Locale.US, "%.1f MB", mb)
        val gb = mb / 1024.0
        return String.format(Locale.US, "%.2f GB", gb)
    }

    fun sanitizeFileName(name: String): String {
        return name.replace(Regex("[^a-zA-Z0-9._-]"), "_").take(80)
    }

    fun stripHtml(html: String?): String {
        if (html.isNullOrBlank()) return ""
        return android.text.Html.fromHtml(html, android.text.Html.FROM_HTML_MODE_COMPACT)
            .toString()
            .trim()
    }
    fun formatAnnotationsMarkdown(
        booksById: Map<String, Pair<String, String>>,
        bookmarks: List<Triple<String, String, Float>>,
        highlights: List<Triple<String, String, String?>>
    ): String {
        val bookIds = (bookmarks.map { it.first } + highlights.map { it.first }).distinct()
        if (bookIds.isEmpty()) return ""
        return buildString {
            appendLine("# Pooks Reading Notes")
            bookIds.forEach { bookId ->
                val (title, author) = booksById[bookId] ?: ("Untitled" to "Unknown")
                appendLine()
                appendLine("## $title — $author")
                val bookMarks = bookmarks.filter { it.first == bookId }
                if (bookMarks.isNotEmpty()) {
                    appendLine("### Bookmarks")
                    bookMarks.sortedBy { it.third }.forEach { (_, label, pct) ->
                        appendLine("- $label (${pct.toInt().coerceIn(0, 100)}%)")
                    }
                }
                val bookHighlights = highlights.filter { it.first == bookId }
                if (bookHighlights.isNotEmpty()) {
                    appendLine("### Highlights & Notes")
                    bookHighlights.forEach { (_, quote, note) ->
                        appendLine("> $quote")
                        if (!note.isNullOrBlank()) appendLine("  - Note: $note")
                    }
                }
            }
        }.trim()
    }
}
