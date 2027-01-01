package com.pooks.app.data.repository

import com.pooks.app.data.local.GutenbergDao
import com.pooks.app.data.local.SettingsDataStore
import com.pooks.app.data.model.BookFormat
import com.pooks.app.data.model.BookSource
import com.pooks.app.data.model.DownloadOption
import com.pooks.app.data.model.GutenbergEntryEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.BufferedReader
import java.io.InputStreamReader

/**
 * Manages Project Gutenberg's official CSV catalog imported into a local Room FTS4 table.
 * Refreshes weekly; never scrapes the website and never uses legacy XML OPDS feeds.
 */
class GutenbergCatalogRepository(
    private val gutenbergDao: GutenbergDao,
    private val settingsDataStore: SettingsDataStore,
    private val okHttpClient: OkHttpClient
) {
    companion object {
        const val OFFICIAL_CSV_URL = "https://www.gutenberg.org/cache/epub/feeds/pg_catalog.csv"
        private const val WEEK_MS = 7L * 24L * 60L * 60L * 1000L
        private const val MAX_ROWS_PER_SYNC = 25000 // Bounded for low-end 32-bit storage & speed

        fun officialEpubUrl(gutenbergId: Int): String =
            "https://www.gutenberg.org/ebooks/$gutenbergId.epub3.images"
    }

    suspend fun ensureCatalogFresh(forceRefresh: Boolean = false): Result<Int> =
        withContext(Dispatchers.IO) {
            try {
                val prefs = settingsDataStore.preferences.first()
                val count = gutenbergDao.count()
                val stale = System.currentTimeMillis() - prefs.lastGutenbergSyncAt > WEEK_MS
                if (!forceRefresh && count > 0 && !stale) {
                    return@withContext Result.success(count)
                }

                val request = Request.Builder()
                    .url(OFFICIAL_CSV_URL)
                    .build()

                okHttpClient.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) {
                        return@withContext if (count > 0) Result.success(count)
                        else Result.failure(IllegalStateException("Catalog download failed (${response.code})"))
                    }
                    val body = response.body ?: return@withContext Result.failure(
                        IllegalStateException("Empty catalog response")
                    )

                    val reader = BufferedReader(InputStreamReader(body.byteStream(), Charsets.UTF_8))
                    // Header: Text#,Type,Issued,Title,Language,Authors,Subjects,LoCC,Bookshelves
                    val header = reader.readLine()
                    if (header == null) {
                        return@withContext Result.failure(IllegalStateException("Missing CSV header"))
                    }

                    val batch = ArrayList<GutenbergEntryEntity>(500)
                    var imported = 0
                    if (forceRefresh || stale) {
                        gutenbergDao.clearAll()
                    }

                    var line = reader.readLine()
                    while (line != null && imported < MAX_ROWS_PER_SYNC) {
                        val parsed = parseCatalogLine(line)
                        if (parsed != null) {
                            batch.add(parsed)
                            imported++
                            if (batch.size >= 500) {
                                gutenbergDao.insertBatch(batch)
                                batch.clear()
                            }
                        }
                        line = reader.readLine()
                    }
                    if (batch.isNotEmpty()) {
                        gutenbergDao.insertBatch(batch)
                    }
                    settingsDataStore.setLastGutenbergSyncAt(System.currentTimeMillis())
                    Result.success(imported)
                }
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    suspend fun search(query: String, limit: Int = 30): List<GutenbergEntryEntity> =
        withContext(Dispatchers.IO) {
            val tokens = query
                .replace(Regex("[^a-zA-Z0-9\\s]"), " ")
                .trim()
                .split(Regex("\\s+"))
                .filter { it.length >= 2 }
            if (tokens.isEmpty()) return@withContext emptyList()
            val ftsQuery = tokens.joinToString(" ") { "$it*" }
            runCatching { gutenbergDao.searchFts(ftsQuery, limit) }.getOrDefault(emptyList())
        }

    suspend fun findMatchingDownloads(title: String, language: String?): List<DownloadOption> =
        withContext(Dispatchers.IO) {
            val cleanTitle = title.replace(Regex("[^a-zA-Z0-9\\s]"), " ").trim()
            if (cleanTitle.isEmpty()) return@withContext emptyList()
            val candidates = search(cleanTitle, limit = 15)
                .ifEmpty { gutenbergDao.findByTitleAndLanguage(cleanTitle, language, limit = 15) }
            candidates.map { entry ->
                DownloadOption(
                    id = "pg_${entry.gutenbergId}",
                    source = BookSource.GUTENBERG,
                    format = BookFormat.EPUB,
                    downloadUrl = officialEpubUrl(entry.gutenbergId),
                    title = entry.title,
                    author = entry.authors,
                    language = entry.language
                )
            }
        }

    suspend fun getCatalogCount(): Int = gutenbergDao.count()

    private fun parseCatalogLine(line: String): GutenbergEntryEntity? {
        val cols = parseCsvRow(line)
        if (cols.size < 7) return null
        val id = cols[0].trim().toIntOrNull() ?: return null
        val type = cols[1].trim()
        if (!type.equals("Text", ignoreCase = true)) return null
        val issued = cols[2].trim().takeIf { it.isNotEmpty() }
        val title = cols[3].trim().replace('\n', ' ')
        if (title.isEmpty()) return null
        val lang = cols[4].trim().ifEmpty { "en" }
        val authors = cols[5].trim().ifEmpty { "Unknown" }
        val subjects = cols[6].trim()
        val bookshelves = cols.getOrNull(8)?.trim().orEmpty()
        return GutenbergEntryEntity(
            gutenbergId = id,
            title = title,
            authors = authors,
            language = lang,
            subjects = subjects,
            bookshelves = bookshelves,
            issuedDate = issued
        )
    }

    internal fun parseCsvRow(line: String): List<String> {
        val fields = ArrayList<String>(9)
        val current = StringBuilder()
        var inQuotes = false
        var i = 0
        while (i < line.length) {
            val ch = line[i]
            when {
                ch == '"' -> {
                    if (inQuotes && i + 1 < line.length && line[i + 1] == '"') {
                        current.append('"')
                        i++
                    } else {
                        inQuotes = !inQuotes
                    }
                }
                ch == ',' && !inQuotes -> {
                    fields.add(current.toString())
                    current.clear()
                }
                else -> current.append(ch)
            }
            i++
        }
        fields.add(current.toString())
        return fields
    }
}
