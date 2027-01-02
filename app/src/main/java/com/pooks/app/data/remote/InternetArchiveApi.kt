package com.pooks.app.data.remote

import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass
import retrofit2.http.GET
import retrofit2.http.Path
import retrofit2.http.Query

@JsonClass(generateAdapter = true)
data class InternetArchiveSearchResponse(
    val response: InternetArchiveSearchResults? = null
)

@JsonClass(generateAdapter = true)
data class InternetArchiveSearchResults(
    val docs: List<InternetArchiveSearchDoc> = emptyList()
)

@JsonClass(generateAdapter = true)
data class InternetArchiveSearchDoc(
    val identifier: String = "",
    val title: String = "",
    val creator: Any? = null,
    @Json(name = "licenseurl") val licenseUrls: Any? = null
)

@JsonClass(generateAdapter = true)
data class InternetArchiveMetadataResponse(
    val metadata: InternetArchiveItemMetadata? = null,
    val files: List<InternetArchiveFile> = emptyList()
)

@JsonClass(generateAdapter = true)
data class InternetArchiveItemMetadata(
    val title: String? = null,
    val creator: Any? = null,
    @Json(name = "licenseurl") val licenseUrl: Any? = null
)

@JsonClass(generateAdapter = true)
data class InternetArchiveFile(
    val name: String = "",
    val format: String? = null,
    @Json(name = "private") val isPrivate: Any? = null,
    @Json(name = "size") val size: Any? = null
)

interface InternetArchiveApi {
    @GET("advancedsearch.php")
    suspend fun search(
        @Query("q") query: String,
        @Query("fl[]") fields: List<String> = listOf("identifier", "title", "creator", "licenseurl"),
        @Query("rows") rows: Int = 5,
        @Query("page") page: Int = 1,
        @Query("output") output: String = "json"
    ): InternetArchiveSearchResponse

    @GET("metadata/{identifier}")
    suspend fun getMetadata(
        @Path("identifier") identifier: String
    ): InternetArchiveMetadataResponse
}

/** Only openly licensed or public-domain scans are eligible for in-app downloads. */
object InternetArchivePdfResolver {
    fun isOpenLicense(licenseUrls: Any?): Boolean =
        licenseUrls.asStringList().any { raw ->
            val value = raw.trim().lowercase()
            value.contains("publicdomain") ||
                value.contains("public-domain") ||
                value.contains("creativecommons.org/publicdomain") ||
                value.contains("creativecommons.org/licenses/by/") ||
                value.contains("creativecommons.org/licenses/by-sa/")
        }

    fun selectPdf(files: List<InternetArchiveFile>): String? =
        files.asSequence()
            .filter { file ->
                file.name.endsWith(".pdf", ignoreCase = true) &&
                    file.isPrivate?.toString()?.equals("true", ignoreCase = true) != true &&
                    file.format.orEmpty().contains("pdf", ignoreCase = true)
            }
            // Prefer the archive's searchable full-text PDF over a cover or a
            // small preview, then prefer the largest complete candidate.
            .maxWithOrNull(
                compareBy<InternetArchiveFile> {
                    when {
                        it.format.equals("Text PDF", ignoreCase = true) -> 2
                        it.format.orEmpty().contains("text", ignoreCase = true) -> 1
                        else -> 0
                    }
                }.thenBy { it.size.toLongOrNull() }
            )?.name

    fun buildDownloadUrl(identifier: String, filename: String): String? {
        if (!identifier.matches(Regex("[A-Za-z0-9._-]{1,180}"))) return null
        if (filename.isBlank() || filename.startsWith("/") || filename.contains("..")) return null
        val encoded = java.net.URLEncoder.encode(filename, "UTF-8").replace("+", "%20")
        return "https://archive.org/download/$identifier/$encoded"
    }
}

private fun Any?.toLongOrNull(): Long? = when (this) {
    is Number -> toLong().takeIf { it >= 0L }
    is String -> runCatching { java.lang.Long.parseLong(trim()) }
        .getOrNull()
        ?.takeIf { it >= 0L }
    else -> null
}

private fun Any?.asStringList(): List<String> = when (this) {
    is String -> listOf(this)
    is List<*> -> filterIsInstance<String>()
    else -> emptyList()
}
