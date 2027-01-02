package com.pooks.app.worker

import android.app.NotificationManager
import android.content.Context
import android.content.pm.ServiceInfo
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.work.CoroutineWorker
import androidx.work.ForegroundInfo
import androidx.work.WorkerParameters
import com.pooks.app.R
import com.pooks.app.PooksApp
import com.pooks.app.data.model.BookFormat
import com.pooks.app.data.model.BookSource
import com.pooks.app.data.model.DownloadStatus
import com.pooks.app.reader.PublicationOpenResult
import com.pooks.app.util.BookUtils
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Request
import java.io.File
import java.io.BufferedOutputStream
import java.io.FileOutputStream

private class DownloadHttpException(val statusCode: Int) :
    java.io.IOException("HTTP $statusCode")

class BookDownloadWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    companion object {
        const val KEY_BOOK_ID = "book_id"
        const val KEY_TITLE = "title"
        const val KEY_URL = "url"
        const val KEY_FORMAT = "format"
        const val KEY_SOURCE = "source"
        const val NOTIFICATION_CHANNEL_ID = "pooks_downloads"
    }

    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val bookId = inputData.getString(KEY_BOOK_ID) ?: return@withContext Result.failure()
        val title = inputData.getString(KEY_TITLE) ?: "Book"
        val url = inputData.getString(KEY_URL) ?: return@withContext Result.failure()
        if (!url.startsWith("https://")) return@withContext Result.failure()
        val formatName = inputData.getString(KEY_FORMAT) ?: BookFormat.EPUB.name
        val sourceName = inputData.getString(KEY_SOURCE) ?: BookSource.GUTENBERG.name
        val format = BookFormat.entries.firstOrNull { it.name == formatName } ?: BookFormat.EPUB

        val app = applicationContext as PooksApp
        val bookDao = app.container.database.bookDao()
        val okHttp = app.container.downloadOkHttpClient
        val readiumEngine = app.container.readiumEngine

        val booksDir = File(applicationContext.filesDir, "books").apply { mkdirs() }
        val tmpDir = File(booksDir, ".downloads").apply { mkdirs() }
        val tempFile = File(tmpDir, "${BookUtils.sanitizeFileName(bookId)}.part.${format.extension}")
        val finalFile = File(booksDir, "${BookUtils.sanitizeFileName(bookId)}.${format.extension}")

        val notifId = bookId.hashCode() and 0x7FFFFFFF
        val notificationManager =
            applicationContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        try {
            setForeground(createForegroundInfo(notifId, title, 0, indeterminate = true))
        } catch (_: Exception) {
            // Proceed even if notification permission was denied
        }

        if (!BookUtils.hasEnoughFreeSpace(booksDir, 30L * 1024L * 1024L)) {
            bookDao.updateDownloadState(
                bookId, DownloadStatus.FAILED.name, 0,
                "Not enough free storage space.", id.toString()
            )
            return@withContext Result.failure()
        }

        bookDao.updateDownloadState(bookId, DownloadStatus.DOWNLOADING.name, 0, null, id.toString())

        try {
            val candidates = downloadCandidates(url, bookId, format, sourceName)
            var downloadedAndValidated = false
            var lastDownloadError: String? = null
            var validationFailure: PublicationOpenResult.Failure? = null
            var retryableFailure: java.io.IOException? = null

            for (candidate in candidates) {
                tempFile.delete()
                try {
                    val request = Request.Builder()
                        .url(candidate)
                        .header("Accept", "application/epub+zip, application/pdf, application/octet-stream, */*")
                        .build()
                    okHttp.newCall(request).execute().use { response ->
                        if (!response.isSuccessful) {
                            throw DownloadHttpException(response.code)
                        }
                        val body = response.body
                            ?: throw java.io.IOException("The server returned an empty file.")
                        val contentType = body.contentType()?.toString()?.lowercase().orEmpty()
                        if (contentType.contains("text/html")) {
                            throw java.io.IOException("The server returned a web page instead of a book file.")
                        }

                        val totalBytes = body.contentLength()
                        var downloaded = 0L
                        var lastProgress = -1
                        var lastPersistedProgress = -2
                        var lastProgressUpdateAt = android.os.SystemClock.elapsedRealtime()
                        body.byteStream().use { input ->
                            BufferedOutputStream(FileOutputStream(tempFile), 256 * 1024).use { output ->
                                val buffer = ByteArray(256 * 1024)
                                var read = input.read(buffer)
                                while (read != -1) {
                                    if (isStopped) {
                                        tempFile.delete()
                                        bookDao.updateDownloadState(bookId, DownloadStatus.NONE.name, 0, null, null)
                                        return@withContext Result.failure()
                                    }
                                    output.write(buffer, 0, read)
                                    downloaded += read
                                    if (totalBytes > 0) {
                                        val pct = ((downloaded * 100) / totalBytes).toInt().coerceIn(0, 99)
                                        if (pct != lastProgress) {
                                            lastProgress = pct
                                            val now = android.os.SystemClock.elapsedRealtime()
                                            if (pct - lastPersistedProgress >= 2 || now - lastProgressUpdateAt >= 650L || pct >= 99) {
                                                lastPersistedProgress = pct
                                                lastProgressUpdateAt = now
                                                bookDao.updateDownloadState(bookId, DownloadStatus.DOWNLOADING.name, pct, null, id.toString())
                                                runCatching {
                                                    notificationManager.notify(notifId, buildNotification(title, pct, indeterminate = false))
                                                }
                                            }
                                        }
                                    }
                                    read = input.read(buffer)
                                }
                                output.flush()
                            }
                        }
                    }

                    if (tempFile.length() < 64L) {
                        throw java.io.IOException("The downloaded file is incomplete.")
                    }
                    when (val validation = readiumEngine.validateFile(tempFile)) {
                        is PublicationOpenResult.Success -> {
                            downloadedAndValidated = true
                            break
                        }
                        is PublicationOpenResult.Failure -> {
                            validationFailure = validation
                            lastDownloadError = validation.userMessage
                        }
                    }
                } catch (cancelled: CancellationException) {
                    tempFile.delete()
                    throw cancelled
                } catch (e: DownloadHttpException) {
                    lastDownloadError = e.localizedMessage ?: "The download server returned an error."
                    if (e.statusCode == 408 || e.statusCode == 425 || e.statusCode == 429 || e.statusCode in 500..599) {
                        retryableFailure = e
                    }
                } catch (e: java.io.IOException) {
                    retryableFailure = e
                    lastDownloadError = e.localizedMessage ?: "Network or storage error."
                } catch (e: Exception) {
                    lastDownloadError = e.localizedMessage ?: "Download failed."
                }
            }

            if (!downloadedAndValidated) {
                tempFile.delete()
                val message = validationFailure?.userMessage
                    ?: lastDownloadError
                    ?: "The book could not be downloaded. Please retry."
                if (retryableFailure != null && runAttemptCount < 4) {
                    bookDao.updateDownloadState(bookId, DownloadStatus.QUEUED.name, 0, "Connection interrupted. Retrying automatically…", id.toString())
                    return@withContext Result.retry()
                }
                bookDao.updateDownloadState(bookId, DownloadStatus.FAILED.name, 0, message, id.toString())
                return@withContext Result.failure()
            }

            // Atomic move to final path
            if (finalFile.exists()) finalFile.delete()
            if (!tempFile.renameTo(finalFile)) {
                tempFile.copyTo(finalFile, overwrite = true)
                tempFile.delete()
            }

            val hash = BookUtils.computeSha256(finalFile)
            bookDao.markDownloadComplete(
                id = bookId,
                path = finalFile.absolutePath,
                sizeBytes = finalFile.length(),
                hash = hash,
                status = DownloadStatus.COMPLETED.name,
                format = format.name,
                source = sourceName
            )
            Result.success()
        } catch (cancelled: CancellationException) {
            tempFile.delete()
            throw cancelled
        } catch (e: Exception) {
            tempFile.delete()
            val msg = e.localizedMessage ?: "Download interrupted."
            if (runAttemptCount < 4) {
                bookDao.updateDownloadState(bookId, DownloadStatus.QUEUED.name, 0, "Download interrupted. Retrying automatically…", id.toString())
                Result.retry()
            } else {
                bookDao.updateDownloadState(bookId, DownloadStatus.FAILED.name, 0, msg, id.toString())
                Result.failure()
            }
        }
    }

    private fun downloadCandidates(
        originalUrl: String,
        bookId: String,
        format: BookFormat,
        sourceName: String
    ): List<String> {
        if (sourceName != BookSource.GUTENBERG.name) return listOf(originalUrl)
        val gutenbergId = bookId.removePrefix("pg_").toIntOrNull() ?: return listOf(originalUrl)
        val base = "https://www.gutenberg.org/ebooks/$gutenbergId"
        val officialCandidates = when (format) {
            BookFormat.EPUB -> listOf(
                "$base.epub3.images",
                "$base.epub3.noimages",
                "$base.epub.images",
                "$base.epub.noimages"
            )
            BookFormat.PDF -> listOf(
                "$base.pdf.images",
                "$base.pdf.noimages"
            )
        }
        return (listOf(originalUrl) + officialCandidates).distinct().filter { candidate ->
            val uri = runCatching { java.net.URI(candidate) }.getOrNull()
            uri?.scheme == "https" && uri.host in setOf("www.gutenberg.org", "gutenberg.org")
        }
    }

    private fun buildNotification(title: String, progress: Int, indeterminate: Boolean) =
        NotificationCompat.Builder(applicationContext, NOTIFICATION_CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("Downloading $title")
            .setContentText(if (indeterminate) "Starting..." else "$progress%")
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setProgress(100, progress, indeterminate)
            .build()

    private fun createForegroundInfo(notificationId: Int, title: String, progress: Int, indeterminate: Boolean): ForegroundInfo {
        val notification = buildNotification(title, progress, indeterminate)
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ForegroundInfo(notificationId, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } else {
            ForegroundInfo(notificationId, notification)
        }
    }
}
