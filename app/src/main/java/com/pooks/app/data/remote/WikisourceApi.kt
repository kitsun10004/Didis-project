package com.pooks.app.data.remote

import com.squareup.moshi.JsonClass
import retrofit2.http.GET
import retrofit2.http.Query
import java.net.URLEncoder

@JsonClass(generateAdapter = true)
data class WikisourceSearchResponse(
    val query: WikisourceQueryResult? = null
)

@JsonClass(generateAdapter = true)
data class WikisourceQueryResult(
    val search: List<WikisourceSearchItem>? = null
)

@JsonClass(generateAdapter = true)
data class WikisourceSearchItem(
    val pageid: Long = 0L,
    val title: String = "",
    val snippet: String? = null
)

interface WikisourceApi {
    @GET("api.php")
    suspend fun searchPages(
        @Query("action") action: String = "query",
        @Query("list") list: String = "search",
        @Query("format") format: String = "json",
        @Query("srlimit") limit: Int = 6,
        @Query("srnamespace") namespace: Int = 0,
        @Query("srsearch") query: String
    ): WikisourceSearchResponse
}

/**
 * Builds WS Export's direct-download URL, not the interactive export form URL.
 *
 * The export service expects explicit format identifiers: epub-3 and pdf-a4.
 * The shorter "epub" and "pdf" values are retained as caller-friendly aliases.
 */
object WikisourceExport {
    private const val DOWNLOAD_BASE_URL = "https://ws-export-app.wmcloud.org/"

    fun buildDownloadUrl(pageTitle: String, format: String = "epub", lang: String = "en"): String {
        val exportFormat = when (format.trim().lowercase()) {
            "epub", "epub-3" -> "epub-3"
            "pdf", "pdf-a4" -> "pdf-a4"
            "pdf-a5" -> "pdf-a5"
            "pdf-a6" -> "pdf-a6"
            "pdf-letter" -> "pdf-letter"
            else -> throw IllegalArgumentException("Unsupported Wikisource export format: $format")
        }
        val safeLanguage = lang.trim().lowercase().takeIf { it.matches(Regex("[a-z]{2,3}")) }
            ?: throw IllegalArgumentException("Invalid Wikisource language code: $lang")
        val encodedTitle = URLEncoder.encode(pageTitle.replace(' ', '_'), "UTF-8")
        return "$DOWNLOAD_BASE_URL?format=$exportFormat&lang=$safeLanguage&page=$encodedTitle"
    }
}
