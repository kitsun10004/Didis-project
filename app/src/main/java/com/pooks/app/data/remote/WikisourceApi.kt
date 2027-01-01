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

object WikisourceExport {
    fun buildDownloadUrl(pageTitle: String, format: String = "epub", lang: String = "en"): String {
        val encoded = URLEncoder.encode(pageTitle.replace(" ", "_"), "UTF-8")
        return "https://ws-export.wmcloud.org/?lang=$lang&format=$format&page=$encoded"
    }
}
