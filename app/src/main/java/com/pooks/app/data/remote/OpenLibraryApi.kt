package com.pooks.app.data.remote

import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass
import retrofit2.http.GET
import retrofit2.http.Path
import retrofit2.http.Query

@JsonClass(generateAdapter = true)
data class OpenLibrarySearchResponse(
    val numFound: Int = 0,
    val docs: List<OpenLibraryDoc>? = null
)

@JsonClass(generateAdapter = true)
data class OpenLibraryDoc(
    val key: String? = null,
    val title: String? = null,
    @Json(name = "author_name") val authorName: List<String>? = null,
    @Json(name = "first_publish_year") val firstPublishYear: Int? = null,
    val isbn: List<String>? = null,
    @Json(name = "cover_i") val coverId: Long? = null,
    @Json(name = "number_of_pages_median") val pagesMedian: Int? = null,
    val language: List<String>? = null,
    val subject: List<String>? = null,
    @Json(name = "ratings_average") val ratingsAverage: Float? = null,
    val ia: List<String>? = null
)

@JsonClass(generateAdapter = true)
data class OpenLibrarySubjectResponse(
    val name: String? = null,
    @Json(name = "work_count") val workCount: Int = 0,
    val works: List<OpenLibrarySubjectWork>? = null
)

@JsonClass(generateAdapter = true)
data class OpenLibrarySubjectWork(
    val key: String? = null,
    val title: String? = null,
    val authors: List<OpenLibraryWorkAuthor>? = null,
    @Json(name = "cover_id") val coverId: Long? = null,
    @Json(name = "first_publish_year") val firstPublishYear: Int? = null,
    val subject: List<String>? = null,
    val ia: String? = null
)

@JsonClass(generateAdapter = true)
data class OpenLibraryWorkAuthor(
    val name: String? = null,
    val key: String? = null
)

@JsonClass(generateAdapter = true)
data class OpenLibraryWorkDetail(
    val key: String? = null,
    val title: String? = null,
    val description: Any? = null,
    val subjects: List<String>? = null,
    val covers: List<Long>? = null
) {
    fun descriptionText(): String? = when (description) {
        is String -> description
        is Map<*, *> -> description["value"] as? String
        else -> null
    }
}

interface OpenLibraryApi {
    @GET("search.json")
    suspend fun search(
        @Query("q") query: String,
        @Query("page") page: Int = 1,
        @Query("limit") limit: Int = 20,
        @Query("sort") sort: String? = null
    ): OpenLibrarySearchResponse

    @GET("subjects/{subject}.json")
    suspend fun getSubjectWorks(
        @Path("subject") subject: String,
        @Query("limit") limit: Int = 20,
        @Query("offset") offset: Int = 0
    ): OpenLibrarySubjectResponse

    @GET("works/{workId}.json")
    suspend fun getWorkDetail(
        @Path("workId") workId: String
    ): OpenLibraryWorkDetail
}

fun openLibraryCoverUrl(coverId: Long?, size: String = "M"): String? {
    if (coverId == null || coverId <= 0L) return null
    return "https://covers.openlibrary.org/b/id/$coverId-$size.jpg"
}
