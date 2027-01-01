package com.pooks.app.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.pooks.app.data.model.BookEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface BookDao {
    @Query("SELECT * FROM books WHERE onShelf = 1 ORDER BY shelfOrder ASC, addedAt DESC")
    fun observeShelfBooks(): Flow<List<BookEntity>>

    @Query("SELECT * FROM books ORDER BY addedAt DESC")
    fun observeAllBooks(): Flow<List<BookEntity>>

    @Query("SELECT * FROM books WHERE onShelf = 1 AND lastOpenedAt > 0 ORDER BY lastOpenedAt DESC LIMIT 1")
    fun observeMostRecentlyOpened(): Flow<BookEntity?>

    @Query("SELECT * FROM books WHERE id = :id LIMIT 1")
    fun observeBookById(id: String): Flow<BookEntity?>

    @Query("SELECT * FROM books WHERE id = :id LIMIT 1")
    suspend fun getBookById(id: String): BookEntity?

    @Query("SELECT * FROM books")
    suspend fun getAllBooksOnce(): List<BookEntity>

    @Query("SELECT * FROM books WHERE isbn = :isbn LIMIT 1")
    suspend fun findByIsbn(isbn: String): BookEntity?

    @Query("SELECT * FROM books WHERE contentHash = :hash LIMIT 1")
    suspend fun findByContentHash(hash: String): BookEntity?

    @Query("SELECT * FROM books WHERE googleBooksId = :googleBooksId LIMIT 1")
    suspend fun findByGoogleBooksId(googleBooksId: String): BookEntity?

    @Query("SELECT COALESCE(MAX(shelfOrder), -1) + 1 FROM books WHERE onShelf = 1")
    suspend fun getNextShelfOrder(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertBook(book: BookEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertBooks(books: List<BookEntity>)

    @Update
    suspend fun updateBook(book: BookEntity)

    @Query("UPDATE books SET shelfOrder = :order, updatedAt = :updatedAt WHERE id = :id")
    suspend fun updateShelfOrder(id: String, order: Int, updatedAt: Long = System.currentTimeMillis())

    @Query("UPDATE books SET onShelf = :onShelf, updatedAt = :updatedAt WHERE id = :id")
    suspend fun setOnShelf(id: String, onShelf: Boolean, updatedAt: Long = System.currentTimeMillis())

    @Query("UPDATE books SET progressPercent = :progress, lastLocatorJson = :locatorJson, lastReadAt = :now, lastOpenedAt = :now, updatedAt = :now WHERE id = :id")
    suspend fun updateReadingProgress(
        id: String,
        progress: Float,
        locatorJson: String?,
        now: Long = System.currentTimeMillis()
    )

    @Query("UPDATE books SET lastOpenedAt = :now, updatedAt = :now WHERE id = :id")
    suspend fun markOpened(id: String, now: Long = System.currentTimeMillis())

    @Query("UPDATE books SET downloadStatus = :status, downloadProgress = :progress, downloadError = :error, workManagerId = :workId, updatedAt = :updatedAt WHERE id = :id")
    suspend fun updateDownloadState(
        id: String,
        status: String,
        progress: Int,
        error: String?,
        workId: String?,
        updatedAt: Long = System.currentTimeMillis()
    )

    @Query("UPDATE books SET localFilePath = :path, fileSizeBytes = :sizeBytes, contentHash = :hash, downloadStatus = :status, downloadProgress = 100, downloadError = NULL, format = :format, source = :source, updatedAt = :updatedAt WHERE id = :id")
    suspend fun markDownloadComplete(
        id: String,
        path: String,
        sizeBytes: Long,
        hash: String?,
        status: String,
        format: String,
        source: String,
        updatedAt: Long = System.currentTimeMillis()
    )

    @Query("UPDATE books SET localFilePath = NULL, fileSizeBytes = 0, downloadStatus = 'NONE', downloadProgress = 0, updatedAt = :updatedAt WHERE id = :id")
    suspend fun clearDownloadedFile(id: String, updatedAt: Long = System.currentTimeMillis())

    @Query("UPDATE books SET dominantColor = :color WHERE id = :id")
    suspend fun updateDominantColor(id: String, color: Int)

    @Query("DELETE FROM books WHERE id = :id")
    suspend fun deleteBookById(id: String)

    @Query("DELETE FROM books")
    suspend fun deleteAllBooks()

    @Query("SELECT COALESCE(SUM(fileSizeBytes), 0) FROM books WHERE localFilePath IS NOT NULL")
    suspend fun getTotalBookStorageBytes(): Long

    @Query("SELECT id FROM books WHERE onShelf = 1")
    fun observeShelfBookIds(): Flow<List<String>>
}
