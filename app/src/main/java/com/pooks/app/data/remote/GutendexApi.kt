package com.pooks.app.data.remote

import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass
import retrofit2.http.GET
import retrofit2.http.Path
import retrofit2.http.Query

@JsonClass(generateAdapter = true)
data class GutendexResponse(
    val count: Int = 0,
    val next: String? = null,
    val previous: String? = null,
    val results: List<GutendexBook> = emptyList()
)

@JsonClass(generateAdapter = true)
data class GutendexBook(
    val id: Int,
    val title: String = "",
    val authors: List<GutendexPerson> = emptyList(),
    val summaries: List<String> = emptyList(),
    val subjects: List<String> = emptyList(),
    val bookshelves: List<String> = emptyList(),
    val languages: List<String> = emptyList(),
    @Json(name = "media_type") val mediaType: String? = null,
    val formats: Map<String, String> = emptyMap(),
    @Json(name = "download_count") val downloadCount: Int = 0
)

@JsonClass(generateAdapter = true)
data class GutendexPerson(
    val name: String = "",
    @Json(name = "birth_year") val birthYear: Int? = null,
    @Json(name = "death_year") val deathYear: Int? = null
)

interface GutendexApi {
    @GET("books/")
    suspend fun getBooks(
        @Query("search") search: String? = null,
        @Query("topic") topic: String? = null,
        @Query("languages") languages: String? = null,
        @Query("sort") sort: String = "popular",
        @Query("page") page: Int = 1
    ): GutendexResponse

    @GET("books/{id}/")
    suspend fun getBook(@Path("id") id: Int): GutendexBook
}
