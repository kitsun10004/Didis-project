package com.pooks.app.reader

import android.content.Context
import android.graphics.Bitmap
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import androidx.core.graphics.createBitmap
import com.pooks.app.data.model.BookFormat
import com.pooks.app.util.BookUtils
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.readium.adapter.pdfium.document.PdfiumDocumentFactory
import org.readium.r2.shared.publication.Publication
import org.readium.r2.shared.publication.services.cover
import org.readium.r2.shared.publication.services.isRestricted
import org.readium.r2.shared.publication.services.protectionError
import org.readium.r2.shared.util.ErrorException
import org.readium.r2.shared.util.asset.AssetRetriever
import org.readium.r2.shared.util.getOrElse
import org.readium.r2.shared.util.http.DefaultHttpClient
import org.readium.r2.shared.util.toUrl
import org.readium.r2.streamer.PublicationOpener
import org.readium.r2.streamer.parser.DefaultPublicationParser
import java.io.File
import java.io.FileOutputStream

sealed class PublicationOpenResult {
    data class Success(val publication: Publication) : PublicationOpenResult()
    data class Failure(val userMessage: String, val isDrm: Boolean = false, val isPassword: Boolean = false) :
        PublicationOpenResult()
}

data class ExtractedBookMetadata(
    val title: String,
    val author: String,
    val pageCount: Int?,
    val language: String?,
    val description: String?,
    val format: BookFormat,
    val localCoverPath: String?,
    val dominantColor: Int?
)

class ReadiumEngine(private val context: Context) {
    private val httpClient = DefaultHttpClient()
    private val assetRetriever = AssetRetriever(
        contentResolver = context.contentResolver,
        httpClient = httpClient
    )
    private val publicationOpener = PublicationOpener(
        publicationParser = DefaultPublicationParser(
            context = context,
            httpClient = httpClient,
            assetRetriever = assetRetriever,
            pdfFactory = PdfiumDocumentFactory(context)
        )
    )

    private val mutex = Mutex()
    private val openPublications = LinkedHashMap<String, Publication>()

    suspend fun openPublication(bookId: String, file: File): PublicationOpenResult =
        withContext(Dispatchers.IO) {
            if (!file.exists() || file.length() == 0L) {
                return@withContext PublicationOpenResult.Failure("This book file is missing or empty.")
            }
            mutex.withLock {
                openPublications[bookId]?.let { existing ->
                    return@withContext PublicationOpenResult.Success(existing)
                }
            }
            val result = openFileInternal(file)
            if (result is PublicationOpenResult.Success) {
                mutex.withLock {
                    // Keep memory footprint small for 32-bit phones: hold at most 2 open publications
                    while (openPublications.size >= 2) {
                        val oldestKey = openPublications.keys.firstOrNull() ?: break
                        openPublications.remove(oldestKey)?.close()
                    }
                    openPublications[bookId] = result.publication
                }
            }
            result
        }

    suspend fun validateFile(file: File): PublicationOpenResult = withContext(Dispatchers.IO) {
        if (!file.exists() || file.length() < 64L) {
            return@withContext PublicationOpenResult.Failure("The file is empty or incomplete.")
        }
        val result = openFileInternal(file)
        if (result is PublicationOpenResult.Success) {
            result.publication.close()
        }
        result
    }

    private suspend fun openFileInternal(file: File): PublicationOpenResult {
        return try {
            val asset = assetRetriever.retrieve(file.toUrl(isDirectory = false)).getOrElse { error ->
                return PublicationOpenResult.Failure(classifyError(error.message))
            }
            val publication = publicationOpener.open(asset, allowUserInteraction = false)
                .getOrElse { error ->
                    asset.close()
                    return classifyOpenError(error.message)
                }
            if (publication.isRestricted) {
                val restrictionMsg = publication.protectionError?.message.orEmpty()
                publication.close()
                return classifyOpenError(restrictionMsg, forceRestricted = true)
            }
            PublicationOpenResult.Success(publication)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (e: ErrorException) {
            classifyOpenError(e.error.message)
        } catch (e: Exception) {
            classifyOpenError(e.localizedMessage)
        }
    }

    suspend fun extractMetadata(file: File, coverOutputDir: File): Result<ExtractedBookMetadata> =
        withContext(Dispatchers.IO) {
            val openResult = openFileInternal(file)
            if (openResult is PublicationOpenResult.Failure) {
                return@withContext Result.failure(IllegalStateException(openResult.userMessage))
            }
            val publication = (openResult as PublicationOpenResult.Success).publication
            try {
                val isPdf = file.extension.equals("pdf", ignoreCase = true) ||
                    publication.conformsTo(Publication.Profile.PDF)
                val format = if (isPdf) BookFormat.PDF else BookFormat.EPUB
                val title = publication.metadata.title?.trim()
                    ?.takeIf { it.isNotEmpty() }
                    ?: file.nameWithoutExtension.replace('_', ' ').trim().ifEmpty { "Untitled" }
                val author = publication.metadata.authors
                    .mapNotNull { it.name.trim().takeIf { n -> n.isNotEmpty() } }
                    .joinToString(", ")
                    .ifEmpty { "Unknown Author" }
                val pageCount = publication.metadata.numberOfPages
                    ?: if (isPdf) publication.readingOrder.size.takeIf { it > 0 } else null
                val language = publication.metadata.languages.firstOrNull()
                val description = publication.metadata.description?.let { BookUtils.stripHtml(it) }
                    ?.takeIf { it.isNotBlank() }

                if (!coverOutputDir.exists()) coverOutputDir.mkdirs()
                val coverFile = File(coverOutputDir, "cover_${System.currentTimeMillis()}.jpg")
                var savedCoverPath: String? = null
                var dominantColor: Int? = null

                val coverBitmap = try {
                    publication.cover()
                        ?: if (isPdf) renderPdfFirstPage(file) else null
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    if (isPdf) renderPdfFirstPage(file) else null
                }

                if (coverBitmap != null) {
                    try {
                        val scaled = downscaleBitmap(coverBitmap, maxWidth = 420)
                        dominantColor = BookUtils.extractDominantColor(scaled)
                        FileOutputStream(coverFile).use { out ->
                            scaled.compress(Bitmap.CompressFormat.JPEG, 82, out)
                        }
                        savedCoverPath = coverFile.absolutePath
                        if (scaled !== coverBitmap) scaled.recycle()
                    } finally {
                        coverBitmap.recycle()
                    }
                }

                Result.success(
                    ExtractedBookMetadata(
                        title = title,
                        author = author,
                        pageCount = pageCount,
                        language = language,
                        description = description,
                        format = format,
                        localCoverPath = savedCoverPath,
                        dominantColor = dominantColor
                    )
                )
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (e: Exception) {
                Result.failure(e)
            } finally {
                publication.close()
            }
        }

    private fun renderPdfFirstPage(file: File): Bitmap? {
        var fd: ParcelFileDescriptor? = null
        var renderer: PdfRenderer? = null
        var page: PdfRenderer.Page? = null
        return try {
            fd = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
            renderer = PdfRenderer(fd)
            if (renderer.pageCount <= 0) return null
            page = renderer.openPage(0)
            val targetWidth = 400
            val scale = targetWidth.toFloat() / page.width.coerceAtLeast(1)
            val targetHeight = (page.height * scale).toInt().coerceIn(200, 720)
            val bitmap = createBitmap(targetWidth, targetHeight, Bitmap.Config.ARGB_8888)
            bitmap.eraseColor(android.graphics.Color.WHITE)
            page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
            bitmap
        } catch (_: Exception) {
            null
        } finally {
            try { page?.close() } catch (_: Exception) {}
            try { renderer?.close() } catch (_: Exception) {}
            try { fd?.close() } catch (_: Exception) {}
        }
    }

    private fun downscaleBitmap(source: Bitmap, maxWidth: Int): Bitmap {
        if (source.width <= maxWidth) return source
        val ratio = maxWidth.toFloat() / source.width.toFloat()
        val height = (source.height * ratio).toInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(source, maxWidth, height, true)
    }

    suspend fun closePublication(bookId: String) {
        mutex.withLock {
            openPublications.remove(bookId)?.close()
        }
    }

    suspend fun closeAll() {
        mutex.withLock {
            openPublications.values.forEach { it.close() }
            openPublications.clear()
        }
    }

    private fun classifyOpenError(message: String?, forceRestricted: Boolean = false): PublicationOpenResult.Failure {
        val lower = message.orEmpty().lowercase()
        return when {
            lower.contains("password") || lower.contains("credential") || lower.contains("encrypted") ->
                PublicationOpenResult.Failure(
                    "This file is password-locked and can't be opened here.",
                    isPassword = true
                )
            forceRestricted || lower.contains("drm") || lower.contains("lcp") || lower.contains("adobe") || lower.contains("restricted") ->
                PublicationOpenResult.Failure(
                    "This file is protected by DRM and can't be opened in Pooks.",
                    isDrm = true
                )
            else -> PublicationOpenResult.Failure(classifyError(message))
        }
    }

    private fun classifyError(message: String?): String {
        val lower = message.orEmpty().lowercase()
        return when {
            lower.contains("zip") || lower.contains("corrupt") || lower.contains("invalid") || lower.contains("parse") ->
                "This file appears to be corrupted or isn't a valid EPUB/PDF."
            lower.contains("unsupported") || lower.contains("format") ->
                "Unsupported file format. Please choose an EPUB or PDF file."
            else -> "Couldn't open this book file. Please check that it isn't corrupted or DRM-protected."
        }
    }
}
