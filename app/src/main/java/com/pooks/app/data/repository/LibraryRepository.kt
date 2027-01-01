package com.pooks.app.data.repository

import com.pooks.app.data.local.AnnotationDao
import com.pooks.app.data.local.BookDao
import com.pooks.app.data.model.BookEntity
import com.pooks.app.data.model.BookmarkEntity
import com.pooks.app.data.model.HighlightEntity
import com.pooks.app.data.model.SortOrder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.io.File

class LibraryRepository(
    private val bookDao: BookDao,
    private val annotationDao: AnnotationDao
) {
    fun observeShelfBooks(sortOrder: SortOrder = SortOrder.CUSTOM): Flow<List<BookEntity>> {
        return bookDao.observeShelfBooks().map { list ->
            when (sortOrder) {
                SortOrder.CUSTOM -> list.sortedWith(compareBy<BookEntity> { it.shelfOrder }.thenByDescending { it.addedAt })
                SortOrder.RECENTLY_READ -> list.sortedByDescending { maxOf(it.lastReadAt, it.lastOpenedAt) }
                SortOrder.RECENTLY_ADDED -> list.sortedByDescending { it.addedAt }
                SortOrder.TITLE -> list.sortedBy { it.title.lowercase() }
                SortOrder.AUTHOR -> list.sortedBy { it.author.lowercase() }
            }
        }
    }

    fun observeMostRecentlyOpened(): Flow<BookEntity?> = bookDao.observeMostRecentlyOpened()

    fun observeBookById(id: String): Flow<BookEntity?> = bookDao.observeBookById(id)

    fun observeShelfBookIds(): Flow<List<String>> = bookDao.observeShelfBookIds()

    fun observeBookmarks(bookId: String): Flow<List<BookmarkEntity>> =
        annotationDao.observeBookmarks(bookId)

    fun observeHighlights(bookId: String): Flow<List<HighlightEntity>> =
        annotationDao.observeHighlights(bookId)

    suspend fun getBookById(id: String): BookEntity? = bookDao.getBookById(id)

    suspend fun getAllBooksOnce(): List<BookEntity> = bookDao.getAllBooksOnce()

    suspend fun getAllBookmarksOnce(): List<BookmarkEntity> = annotationDao.getAllBookmarksOnce()

    suspend fun getAllHighlightsOnce(): List<HighlightEntity> = annotationDao.getAllHighlightsOnce()

    suspend fun findByContentHash(hash: String): BookEntity? = bookDao.findByContentHash(hash)

    suspend fun findByIsbn(isbn: String): BookEntity? = bookDao.findByIsbn(isbn)

    suspend fun findByGoogleBooksId(googleId: String): BookEntity? = bookDao.findByGoogleBooksId(googleId)

    suspend fun getNextShelfOrder(): Int = bookDao.getNextShelfOrder()

    suspend fun upsertBook(book: BookEntity) {
        bookDao.upsertBook(book)
    }

    suspend fun upsertBooks(books: List<BookEntity>) {
        bookDao.upsertBooks(books)
    }

    suspend fun removeFromShelf(bookId: String) {
        bookDao.setOnShelf(bookId, onShelf = false)
    }

    suspend fun restoreToShelf(bookId: String) {
        bookDao.setOnShelf(bookId, onShelf = true)
    }

    suspend fun reorderBooks(orderedIds: List<String>) = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        orderedIds.forEachIndexed { index, id ->
            bookDao.updateShelfOrder(id, index, now)
        }
    }

    suspend fun updateReadingProgress(bookId: String, progress: Float, locatorJson: String?) {
        bookDao.updateReadingProgress(bookId, progress.coerceIn(0f, 100f), locatorJson)
    }

    suspend fun markOpened(bookId: String) {
        bookDao.markOpened(bookId)
    }

    suspend fun updateDominantColor(bookId: String, color: Int) {
        bookDao.updateDominantColor(bookId, color)
    }

    suspend fun deleteDownloadedFile(bookId: String) = withContext(Dispatchers.IO) {
        val book = bookDao.getBookById(bookId) ?: return@withContext
        book.localFilePath?.let { path ->
            runCatching { File(path).delete() }
        }
        bookDao.clearDownloadedFile(bookId)
    }

    suspend fun deleteBookCompletely(bookId: String) = withContext(Dispatchers.IO) {
        val book = bookDao.getBookById(bookId)
        book?.localFilePath?.let { path -> runCatching { File(path).delete() } }
        book?.localCoverPath?.let { path -> runCatching { File(path).delete() } }
        annotationDao.deleteBookmarksForBook(bookId)
        annotationDao.deleteHighlightsForBook(bookId)
        bookDao.deleteBookById(bookId)
    }

    suspend fun upsertBookmark(bookmark: BookmarkEntity) {
        annotationDao.upsertBookmark(bookmark)
    }

    suspend fun upsertBookmarks(bookmarks: List<BookmarkEntity>) {
        annotationDao.upsertBookmarks(bookmarks)
    }

    suspend fun deleteBookmark(id: String) {
        annotationDao.deleteBookmark(id)
    }

    suspend fun upsertHighlight(highlight: HighlightEntity) {
        annotationDao.upsertHighlight(highlight)
    }

    suspend fun upsertHighlights(highlights: List<HighlightEntity>) {
        annotationDao.upsertHighlights(highlights)
    }

    suspend fun deleteHighlight(id: String) {
        annotationDao.deleteHighlight(id)
    }

    suspend fun getTotalBookStorageBytes(): Long = bookDao.getTotalBookStorageBytes()
}
