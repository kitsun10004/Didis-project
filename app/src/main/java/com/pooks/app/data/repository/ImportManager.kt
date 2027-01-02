package com.pooks.app.data.repository

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.pooks.app.data.model.BookEntity
import com.pooks.app.data.model.BookFormat
import com.pooks.app.data.model.BookSource
import com.pooks.app.data.model.DownloadStatus
import com.pooks.app.reader.ExtractedBookMetadata
import com.pooks.app.reader.ReadiumEngine
import com.pooks.app.util.BookUtils
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.UUID

data class PendingImport(
    val tempFile: File,
    val contentHash: String?,
    val extracted: ExtractedBookMetadata,
    val duplicateBookTitle: String? = null
)

class ImportManager(
    private val context: Context,
    private val readiumEngine: ReadiumEngine,
    private val libraryRepository: LibraryRepository
) {
    private val booksDir: File by lazy { File(context.filesDir, "books").apply { mkdirs() } }
    private val coversDir: File by lazy { File(context.filesDir, "covers").apply { mkdirs() } }
    private val tempDir: File by lazy { File(context.cacheDir, "import_tmp").apply { mkdirs() } }

    suspend fun stageImport(uri: Uri): Result<PendingImport> = withContext(Dispatchers.IO) {
        if (!BookUtils.hasEnoughFreeSpace(booksDir, 30L * 1024L * 1024L)) {
            return@withContext Result.failure(
                IllegalStateException("Not enough free storage space to import this book.")
            )
        }
        val displayName = queryDisplayName(uri)
        val mime = context.contentResolver.getType(uri).orEmpty()
        val ext = when {
            displayName?.endsWith(".pdf", ignoreCase = true) == true || mime.contains("pdf") -> "pdf"
            displayName?.endsWith(".epub", ignoreCase = true) == true || mime.contains("epub") -> "epub"
            else -> return@withContext Result.failure(
                IllegalArgumentException("Unsupported file type. Please select an EPUB or PDF.")
            )
        }

        val tempFile = File(tempDir, "import_${System.currentTimeMillis()}.$ext")
        try {
            val stream = context.contentResolver.openInputStream(uri)
                ?: return@withContext Result.failure(
                    IllegalStateException("Unable to read the selected file.")
                )
            stream.use { input ->
                FileOutputStream(tempFile).use { output ->
                    val buffer = ByteArray(16 * 1024)
                    var read = input.read(buffer)
                    while (read != -1) {
                        output.write(buffer, 0, read)
                        read = input.read(buffer)
                    }
                    output.fd.sync()
                }
            }
        } catch (cancelled: CancellationException) {
            tempFile.delete()
            throw cancelled
        } catch (e: Exception) {
            tempFile.delete()
            return@withContext Result.failure(
                IllegalStateException("Failed to copy the file: ${e.localizedMessage ?: "read error"}")
            )
        }

        val metaResult = try {
            readiumEngine.extractMetadata(tempFile, coversDir)
        } catch (cancelled: CancellationException) {
            tempFile.delete()
            throw cancelled
        } catch (error: Exception) {
            tempFile.delete()
            return@withContext Result.failure(error)
        }
        if (metaResult.isFailure) {
            tempFile.delete()
            return@withContext Result.failure(
                metaResult.exceptionOrNull()
                    ?: IllegalStateException("This file could not be opened as an EPUB or PDF.")
            )
        }

        val metadata = metaResult.getOrThrow()
        val hash = BookUtils.computeSha256(tempFile)
        val duplicate = hash?.let { libraryRepository.findByContentHash(it) }
        Result.success(
            PendingImport(
                tempFile = tempFile,
                contentHash = hash,
                extracted = metadata,
                duplicateBookTitle = duplicate?.title
            )
        )
    }

    suspend fun finalizeImport(
        pending: PendingImport,
        title: String,
        author: String
    ): Result<BookEntity> = withContext(Dispatchers.IO) {
        val ext = pending.extracted.format.extension
        val bookId = "local_${UUID.randomUUID().toString().replace("-", "").take(16)}"
        val destFile = File(booksDir, "$bookId.$ext")
        val stagingFile = File(booksDir, "$bookId.$ext.part")
        var promoted = false
        var databaseCommitted = false
        try {
            if (!pending.tempFile.isFile || pending.tempFile.length() <= 0L) {
                return@withContext Result.failure(
                    IllegalStateException("The staged import is missing or empty. Please select the file again.")
                )
            }

            // Keep the original staged file intact until the database commit succeeds.
            // Copy into a private .part file, flush it, then atomically promote it.
            FileInputStream(pending.tempFile).use { input ->
                FileOutputStream(stagingFile).use { output ->
                    input.copyTo(output, bufferSize = 64 * 1024)
                    output.fd.sync()
                }
            }
            if (!stagingFile.renameTo(destFile)) {
                throw IllegalStateException("Couldn't prepare the imported book in storage.")
            }
            promoted = true

            val now = System.currentTimeMillis()
            val book = BookEntity(
                id = bookId,
                title = title.trim().ifEmpty { pending.extracted.title },
                author = author.trim().ifEmpty { pending.extracted.author },
                contentHash = pending.contentHash,
                description = pending.extracted.description,
                pageCount = pending.extracted.pageCount,
                language = pending.extracted.language,
                coverUrl = pending.extracted.localCoverPath,
                localCoverPath = pending.extracted.localCoverPath,
                dominantColor = pending.extracted.dominantColor,
                localFilePath = destFile.absolutePath,
                format = pending.extracted.format.name,
                source = BookSource.LOCAL.name,
                downloadStatus = DownloadStatus.COMPLETED.name,
                downloadProgress = 100,
                fileSizeBytes = destFile.length(),
                shelfOrder = libraryRepository.getNextShelfOrder(),
                addedAt = now,
                updatedAt = now,
                onShelf = true
            )
            withContext(NonCancellable) { libraryRepository.upsertBook(book) }
            databaseCommitted = true

            // The database now owns the promoted file. Only now discard the staging copy.
            pending.tempFile.delete()
            Result.success(book)
        } catch (cancelled: CancellationException) {
            stagingFile.delete()
            if (promoted && !databaseCommitted) destFile.delete()
            throw cancelled
        } catch (e: Exception) {
            stagingFile.delete()
            if (promoted && !databaseCommitted) destFile.delete()
            Result.failure(e)
        }
    }

    fun discardPending(pending: PendingImport) {
        pending.tempFile.delete()
        pending.extracted.localCoverPath?.let { path ->
            File(path).takeIf { it.exists() }?.delete()
        }
    }

    private fun queryDisplayName(uri: Uri): String? {
        return try {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { cursor ->
                    if (cursor.moveToFirst()) cursor.getString(0) else null
                }
        } catch (_: Exception) {
            null
        }
    }
}
