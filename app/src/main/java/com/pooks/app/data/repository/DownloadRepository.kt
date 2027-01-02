package com.pooks.app.data.repository

import android.content.Context
import androidx.work.Constraints
import androidx.work.Data
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import com.pooks.app.data.local.BookDao
import com.pooks.app.data.local.SettingsDataStore
import com.pooks.app.data.model.BookDetail
import com.pooks.app.data.model.BookEntity
import com.pooks.app.data.model.DownloadOption
import com.pooks.app.data.model.DownloadStatus
import com.pooks.app.util.BookUtils
import com.pooks.app.worker.BookDownloadWorker
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID
import java.util.concurrent.TimeUnit

class DownloadRepository(
    private val context: Context,
    private val bookDao: BookDao,
    private val settingsDataStore: SettingsDataStore
) {
    private val workManager = WorkManager.getInstance(context)

    suspend fun enqueueDownload(bookDetail: BookDetail, option: DownloadOption): Result<UUID> = withContext(Dispatchers.IO) {
        val uri = runCatching { java.net.URI(option.downloadUrl) }.getOrNull()
        if (uri?.scheme != "https" || uri.host.isNullOrBlank()) {
            return@withContext Result.failure(IllegalArgumentException("This download link is invalid or insecure."))
        }

        val uniqueName = "pooks_download_${bookDetail.id}"
        val activeWork = runCatching { workManager.getWorkInfosForUniqueWork(uniqueName).get() }
            .getOrDefault(emptyList())
            .firstOrNull { !it.state.isFinished }
        if (activeWork != null) return@withContext Result.success(activeWork.id)

        val booksDir = File(context.filesDir, "books").apply { mkdirs() }
        if (!BookUtils.hasEnoughFreeSpace(booksDir, 40L * 1024L * 1024L)) {
            return@withContext Result.failure(IllegalStateException("Not enough free storage space to download this book."))
        }

        // Ensure book record exists in Room
        val existing = bookDao.getBookById(bookDetail.id)
        if (existing?.isDownloaded == true) {
            return@withContext Result.failure(IllegalStateException("This book is already downloaded."))
        }

        val now = System.currentTimeMillis()
        if (existing == null) {
            bookDao.upsertBook(
                BookEntity(
                    id = bookDetail.id,
                    title = bookDetail.title,
                    author = bookDetail.author,
                    isbn = bookDetail.isbn,
                    googleBooksId = bookDetail.googleBooksId,
                    openLibraryKey = bookDetail.openLibraryKey,
                    googleBooksUrl = bookDetail.googleBooksUrl,
                    description = bookDetail.description,
                    publishedYear = bookDetail.publishedYear,
                    pageCount = bookDetail.pageCount,
                    language = bookDetail.language,
                    rating = bookDetail.rating,
                    categoriesCsv = bookDetail.categories.joinToString("|"),
                    coverUrl = bookDetail.coverUrl,
                    dominantColor = bookDetail.dominantColor,
                    format = option.format.name,
                    source = option.source.name,
                    downloadStatus = DownloadStatus.QUEUED.name,
                    shelfOrder = bookDao.getNextShelfOrder(),
                    addedAt = now,
                    updatedAt = now,
                    onShelf = true
                )
            )
        }

        val prefs = settingsDataStore.preferences.first()
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(
                if (prefs.wifiOnlyDownloads) NetworkType.UNMETERED else NetworkType.CONNECTED
            )
            .build()

        val input = Data.Builder()
            .putString(BookDownloadWorker.KEY_BOOK_ID, bookDetail.id)
            .putString(BookDownloadWorker.KEY_TITLE, bookDetail.title)
            .putString(BookDownloadWorker.KEY_URL, option.downloadUrl)
            .putString(BookDownloadWorker.KEY_FORMAT, option.format.name)
            .putString(BookDownloadWorker.KEY_SOURCE, option.source.name)
            .build()

        val request = OneTimeWorkRequestBuilder<BookDownloadWorker>()
            .setConstraints(constraints)
            .setInputData(input)
            .setBackoffCriteria(
                androidx.work.BackoffPolicy.EXPONENTIAL,
                30L,
                TimeUnit.SECONDS
            )
            .addTag("download_${bookDetail.id}")
            .build()

        bookDao.updateDownloadState(
            id = bookDetail.id,
            status = DownloadStatus.QUEUED.name,
            progress = 0,
            error = null,
            workId = request.id.toString()
        )

        workManager.enqueueUniqueWork(
            uniqueName,
            ExistingWorkPolicy.KEEP,
            request
        )
        return@withContext Result.success(request.id)
    }

    suspend fun cancelDownload(bookId: String) {
        workManager.cancelUniqueWork("pooks_download_$bookId")
        bookDao.updateDownloadState(
            id = bookId,
            status = DownloadStatus.NONE.name,
            progress = 0,
            error = null,
            workId = null
        )
    }
}
