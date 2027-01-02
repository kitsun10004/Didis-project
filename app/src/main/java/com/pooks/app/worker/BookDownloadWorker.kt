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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream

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
        val okHttp = app.container.okHttpClient
        val readiumEngine = app.container.readiumEngine

        val booksDir = File(applicationContext.filesDir, "books").apply { mkdirs() }
        val tmpDir = File(applicationContext.cacheDir, "dl_tmp").apply { mkdirs() }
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
            val request = Request.Builder().url(url).build()
            okHttp.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    val msg = "Download failed (HTTP ${response.code})."
                    bookDao.updateDownloadState(bookId, DownloadStatus.FAILED.name, 0, msg, id.toString())
                    return@withContext Result.failure()
                }
                val body = response.body ?: run {
                    bookDao.updateDownloadState(bookId, DownloadStatus.FAILED.name, 0, "Empty response from server.", id.toString())
                    return@withContext Result.failure()
                }

                val totalBytes = body.contentLength()
                var downloaded = 0L
                var lastProgress = -1

                body.byteStream().use { input ->
                    FileOutputStream(tempFile).use { output ->
                        val buffer = ByteArray(16 * 1024)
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
                                    bookDao.updateDownloadState(bookId, DownloadStatus.DOWNLOADING.name, pct, null, id.toString())
                                    runCatching {
                                        notificationManager.notify(notifId, buildNotification(title, pct, indeterminate = false))
                                    }
                                }
                            }
                            read = input.read(buffer)
                        }
                        output.fd.sync()
                    }
                }
            }

            // Validate downloaded file opens cleanly with Readium before moving to final path
            val validation = readiumEngine.validateFile(tempFile)
            if (validation is PublicationOpenResult.Failure) {
                tempFile.delete()
                bookDao.updateDownloadState(
                    bookId, DownloadStatus.FAILED.name, 0,
                    validation.userMessage, id.toString()
                )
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
        } catch (e: Exception) {
            tempFile.delete()
            val msg = e.localizedMessage ?: "Download interrupted. Please retry."
            bookDao.updateDownloadState(bookId, DownloadStatus.FAILED.name, 0, msg, id.toString())
            Result.retry()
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
