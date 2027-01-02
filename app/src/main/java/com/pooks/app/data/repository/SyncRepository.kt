package com.pooks.app.data.repository

import android.content.Context
import androidx.annotation.Keep
import com.pooks.app.R
import com.google.firebase.FirebaseApp
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp
import com.google.firebase.firestore.SetOptions
import com.google.firebase.firestore.WriteBatch
import com.pooks.app.data.model.BookEntity
import com.pooks.app.data.model.BookmarkEntity
import com.pooks.app.data.model.HighlightEntity
import com.pooks.app.data.remote.OperationType
import com.pooks.app.data.remote.handleFirestoreError
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

/**
 * Syncs ONLY library metadata, shelf order, bookmarks/highlights, and reading progress.
 * NEVER uploads or syncs book files.
 */
@Keep
@IgnoreExtraProperties
data class SyncBookDto(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val author: String = "",
    val isbn: String = "",
    val contentHash: String = "",
    val googleBooksId: String = "",
    val openLibraryKey: String = "",
    val publishedYear: String = "",
    val pageCount: Long = 0L,
    val language: String = "",
    val coverUrl: String = "",
    val format: String = "EPUB",
    val source: String = "LOCAL",
    val shelfOrder: Long = 0L,
    val progressPercent: Double = 0.0,
    val lastLocatorJson: String = "",
    val lastReadAtMs: Long = 0L,
    val addedAtMs: Long = 0L,
    val updatedAtMs: Long = 0L,
    val onShelf: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class SyncAnnotationDto(
    @DocumentId val id: String = "",
    val userId: String = "",
    val bookId: String = "",
    val title: String = "",
    val locatorJson: String = "",
    val progressPercent: Double = 0.0,
    val selectedText: String = "",
    val note: String = "",
    val colorHex: String = "#A7C7E7",
    val kind: String = "bookmark",
    val updatedAtMs: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

class SyncRepository(
    private val context: Context,
    private val libraryRepository: LibraryRepository
) {
    private val db: FirebaseFirestore? by lazy {
        runCatching {
            if (FirebaseApp.getApps(context).isEmpty()) return@runCatching null
            val databaseId = context.getString(R.string.firestore_database_id)
            FirebaseFirestore.getInstance(databaseId)
        }.getOrNull()
    }

    private fun requireUserId(): String {
        val uid = FirebaseAuth.getInstance().currentUser?.uid
        if (uid.isNullOrBlank()) {
            throw IllegalStateException("User must be signed in before syncing with Firestore.")
        }
        return uid
    }

    private fun safeDocId(raw: String): String {
        return raw.replace(Regex("[^a-zA-Z0-9_\\-]"), "_").take(120).ifEmpty { "book" }
    }

    suspend fun mergeAndSyncLibrary(): Result<Int> = withContext(Dispatchers.IO) {
        val firestore = db ?: return@withContext Result.success(0)
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return@withContext Result.failure(e)
        }
        val booksPath = "users/$uid/books"
        val annotationsPath = "users/$uid/annotations"

        try {
            val remoteBooksSnap = firestore.collection("users").document(uid)
                .collection("books")
                .get()
                .await()
            val remoteBooks = remoteBooksSnap.toObjects(
                SyncBookDto::class.java,
                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
            )

            val localBooks = libraryRepository.getAllBooksOnce()

            // Deduplicate guest + remote by bookId, ISBN, or contentHash using latest updatedAt (last-write-wins)
            val mergedByKey = LinkedHashMap<String, BookEntity>()
            val remoteById = remoteBooks.associateBy { it.id }

            for (local in localBooks) {
                val matchingRemote = remoteById[safeDocId(local.id)]
                    ?: remoteBooks.firstOrNull { !local.isbn.isNullOrBlank() && it.isbn == local.isbn }
                    ?: remoteBooks.firstOrNull { !local.contentHash.isNullOrBlank() && it.contentHash == local.contentHash }

                if (matchingRemote == null) {
                    mergedByKey[local.id] = local
                } else {
                    val useRemoteProgress = matchingRemote.updatedAtMs > local.updatedAt
                    mergedByKey[local.id] = local.copy(
                        progressPercent = if (useRemoteProgress) matchingRemote.progressPercent.toFloat() else local.progressPercent,
                        lastLocatorJson = if (useRemoteProgress) matchingRemote.lastLocatorJson.ifBlank { local.lastLocatorJson } else local.lastLocatorJson,
                        lastReadAt = maxOf(local.lastReadAt, matchingRemote.lastReadAtMs),
                        shelfOrder = if (matchingRemote.updatedAtMs > local.updatedAt) matchingRemote.shelfOrder.toInt() else local.shelfOrder,
                        onShelf = if (matchingRemote.updatedAtMs > local.updatedAt) matchingRemote.onShelf else local.onShelf,
                        updatedAt = maxOf(local.updatedAt, matchingRemote.updatedAtMs),
                        syncedAt = System.currentTimeMillis()
                    )
                }
            }

            // Add remote-only books as metadata entries (no book files synced!)
            for (remote in remoteBooks) {
                val alreadyMerged = mergedByKey.values.any {
                    safeDocId(it.id) == remote.id ||
                        (!remote.isbn.isBlank() && it.isbn == remote.isbn) ||
                        (!remote.contentHash.isBlank() && it.contentHash == remote.contentHash)
                }
                if (!alreadyMerged && remote.title.isNotBlank()) {
                    mergedByKey[remote.id] = BookEntity(
                        id = remote.id,
                        title = remote.title,
                        author = remote.author.ifBlank { "Unknown" },
                        isbn = remote.isbn.takeIf { it.isNotBlank() },
                        contentHash = remote.contentHash.takeIf { it.isNotBlank() },
                        googleBooksId = remote.googleBooksId.takeIf { it.isNotBlank() },
                        openLibraryKey = remote.openLibraryKey.takeIf { it.isNotBlank() },
                        publishedYear = remote.publishedYear.takeIf { it.isNotBlank() },
                        pageCount = remote.pageCount.toInt().takeIf { it > 0 },
                        language = remote.language.takeIf { it.isNotBlank() },
                        coverUrl = remote.coverUrl.takeIf { it.isNotBlank() },
                        format = remote.format.ifBlank { "EPUB" },
                        source = remote.source.ifBlank { "LOCAL" },
                        shelfOrder = remote.shelfOrder.toInt(),
                        progressPercent = remote.progressPercent.toFloat(),
                        lastLocatorJson = remote.lastLocatorJson.takeIf { it.isNotBlank() },
                        lastReadAt = remote.lastReadAtMs,
                        addedAt = remote.addedAtMs.takeIf { it > 0 } ?: System.currentTimeMillis(),
                        updatedAt = remote.updatedAtMs.takeIf { it > 0 } ?: System.currentTimeMillis(),
                        onShelf = remote.onShelf,
                        syncedAt = System.currentTimeMillis()
                    )
                }
            }

            libraryRepository.upsertBooks(mergedByKey.values.toList())

            // Push merged metadata to Firestore (never includes localFilePath or localCoverPath!)
            val writeOperations = mutableListOf<(WriteBatch) -> Unit>()
            var pushedCount = 0
            for (book in mergedByKey.values) {
                val docId = safeDocId(book.id)
                val ref = firestore.collection("users").document(uid)
                    .collection("books").document(docId)
                val existingRemote = remoteById[docId]
                val payload = linkedMapOf<String, Any?>(
                    "userId" to uid,
                    "title" to book.title.take(240).ifBlank { "Untitled" },
                    "author" to book.author.take(240).ifBlank { "Unknown" },
                    "isbn" to (book.isbn ?: "").take(40),
                    "contentHash" to (book.contentHash ?: "").take(80),
                    "googleBooksId" to (book.googleBooksId ?: "").take(64),
                    "openLibraryKey" to (book.openLibraryKey ?: "").take(80),
                    "publishedYear" to (book.publishedYear ?: "").take(16),
                    "pageCount" to (book.pageCount ?: 0).toLong(),
                    "language" to (book.language ?: "").take(16),
                    "coverUrl" to (book.coverUrl?.takeIf { it.startsWith("https://") } ?: "").take(500),
                    "format" to book.format,
                    "source" to book.source,
                    "shelfOrder" to book.shelfOrder.toLong(),
                    "progressPercent" to book.progressPercent.toDouble(),
                    "lastLocatorJson" to (book.lastLocatorJson ?: "").take(4000),
                    "lastReadAtMs" to book.lastReadAt,
                    "addedAtMs" to book.addedAt,
                    "updatedAtMs" to book.updatedAt,
                    "onShelf" to book.onShelf,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (existingRemote == null) {
                    payload["createdAt"] = FieldValue.serverTimestamp()
                }
                writeOperations += { batch ->
                    batch.set(ref, payload.filterValues { it != null }, SetOptions.merge())
                    Unit
                }
                pushedCount++
            }
            commitInChunks(firestore, writeOperations)

            // Sync bookmarks & highlights
            syncAnnotationsInternal(firestore, uid, annotationsPath)
            Result.success(pushedCount)
        } catch (e: CancellationException) {
            throw e
        } catch (e: FirebaseFirestoreException) {
            handleFirestoreError(e, OperationType.WRITE, booksPath)
            Result.failure(e)
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, booksPath)
            Result.failure(e)
        }
    }

    suspend fun pushBookMetadata(book: BookEntity): Result<Unit> = withContext(Dispatchers.IO) {
        val firestore = db ?: return@withContext Result.success(Unit)
        val uid = FirebaseAuth.getInstance().currentUser?.uid ?: return@withContext Result.success(Unit)
        val docId = safeDocId(book.id)
        val path = "users/$uid/books/$docId"
        try {
            val docRef = firestore.document(path)
            val snapshot = docRef.get().await()
            val payload = linkedMapOf<String, Any>(
                "userId" to uid,
                "title" to book.title.take(240).ifBlank { "Untitled" },
                "author" to book.author.take(240).ifBlank { "Unknown" },
                "isbn" to (book.isbn ?: "").take(40),
                "contentHash" to (book.contentHash ?: "").take(80),
                "googleBooksId" to (book.googleBooksId ?: "").take(64),
                "openLibraryKey" to (book.openLibraryKey ?: "").take(80),
                "publishedYear" to (book.publishedYear ?: "").take(16),
                "pageCount" to (book.pageCount ?: 0).toLong(),
                "language" to (book.language ?: "").take(16),
                "coverUrl" to (book.coverUrl?.takeIf { it.startsWith("https://") } ?: "").take(500),
                "format" to book.format,
                "source" to book.source,
                "shelfOrder" to book.shelfOrder.toLong(),
                "progressPercent" to book.progressPercent.toDouble(),
                "lastLocatorJson" to (book.lastLocatorJson ?: "").take(4000),
                "lastReadAtMs" to book.lastReadAt,
                "addedAtMs" to book.addedAt,
                "updatedAtMs" to book.updatedAt,
                "onShelf" to book.onShelf,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (!snapshot.exists()) {
                payload["createdAt"] = FieldValue.serverTimestamp()
                docRef.set(payload).await()
            } else {
                docRef.update(payload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteUserCloudData(): Result<Unit> = withContext(Dispatchers.IO) {
        val firestore = db ?: return@withContext Result.success(Unit)
        val uid = FirebaseAuth.getInstance().currentUser?.uid ?: return@withContext Result.success(Unit)
        try {
            val books = firestore.collection("users").document(uid).collection("books").get().await()
            val annotations = firestore.collection("users").document(uid).collection("annotations").get().await()
            val deleteOperations = (books.documents + annotations.documents).map { document ->
                { batch: WriteBatch ->
                    batch.delete(document.reference)
                    Unit
                }
            }
            commitInChunks(firestore, deleteOperations)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, "users/$uid")
            Result.failure(e)
        }
    }

    private suspend fun syncAnnotationsInternal(
        firestore: FirebaseFirestore,
        uid: String,
        annotationsPath: String
    ) {
        try {
            val remoteSnap = firestore.collection("users").document(uid)
                .collection("annotations").get().await()
            val remoteList = remoteSnap.toObjects(
                SyncAnnotationDto::class.java,
                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
            )
            val remoteBookmarks = remoteList.filter { it.kind == "bookmark" }
            val remoteHighlights = remoteList.filter { it.kind == "highlight" }

            val localBookmarks = libraryRepository.getAllBookmarksOnce()
            val localHighlights = libraryRepository.getAllHighlightsOnce()

            val mergedBookmarks = (localBookmarks + remoteBookmarks.map {
                BookmarkEntity(
                    id = it.id,
                    bookId = it.bookId,
                    title = it.title,
                    locatorJson = it.locatorJson,
                    progressPercent = it.progressPercent.toFloat(),
                    updatedAt = it.updatedAtMs
                )
            }).groupBy { it.id }.mapValues { (_, items) -> items.maxBy { it.updatedAt } }.values.toList()

            val mergedHighlights = (localHighlights + remoteHighlights.map {
                HighlightEntity(
                    id = it.id,
                    bookId = it.bookId,
                    locatorJson = it.locatorJson,
                    selectedText = it.selectedText,
                    note = it.note.takeIf { n -> n.isNotBlank() },
                    colorHex = it.colorHex.ifBlank { "#A7C7E7" },
                    updatedAt = it.updatedAtMs
                )
            }).groupBy { it.id }.mapValues { (_, items) -> items.maxBy { it.updatedAt } }.values.toList()

            libraryRepository.upsertBookmarks(mergedBookmarks)
            libraryRepository.upsertHighlights(mergedHighlights)

            val remoteIds = remoteList.map { it.id }.toSet()
            val writeOperations = mutableListOf<(WriteBatch) -> Unit>()
            mergedBookmarks.forEach { bm ->
                val docId = safeDocId(bm.id)
                val ref = firestore.collection("users").document(uid).collection("annotations").document(docId)
                val payload = linkedMapOf<String, Any>(
                    "userId" to uid,
                    "bookId" to bm.bookId.take(120),
                    "title" to bm.title.take(200),
                    "locatorJson" to bm.locatorJson.take(4000),
                    "progressPercent" to bm.progressPercent.toDouble(),
                    "selectedText" to "",
                    "note" to "",
                    "colorHex" to "#A7C7E7",
                    "kind" to "bookmark",
                    "updatedAtMs" to bm.updatedAt,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (!remoteIds.contains(docId)) payload["createdAt"] = FieldValue.serverTimestamp()
                writeOperations += { batch ->
                    batch.set(ref, payload, SetOptions.merge())
                    Unit
                }
            }
            mergedHighlights.forEach { hl ->
                val docId = safeDocId(hl.id)
                val ref = firestore.collection("users").document(uid).collection("annotations").document(docId)
                val payload = linkedMapOf<String, Any>(
                    "userId" to uid,
                    "bookId" to hl.bookId.take(120),
                    "title" to "",
                    "locatorJson" to hl.locatorJson.take(4000),
                    "progressPercent" to 0.0,
                    "selectedText" to hl.selectedText.take(2000),
                    "note" to (hl.note ?: "").take(2000),
                    "colorHex" to hl.colorHex.take(16),
                    "kind" to "highlight",
                    "updatedAtMs" to hl.updatedAt,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (!remoteIds.contains(docId)) payload["createdAt"] = FieldValue.serverTimestamp()
                writeOperations += { batch ->
                    batch.set(ref, payload, SetOptions.merge())
                    Unit
                }
            }
            commitInChunks(firestore, writeOperations)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, annotationsPath)
            throw e
        }
    }

    /**
     * Firestore accepts at most 500 writes per batch. Keep headroom below that
     * limit so every sync/delete operation succeeds for larger libraries.
     */
    private suspend fun commitInChunks(
        firestore: FirebaseFirestore,
        operations: List<(WriteBatch) -> Unit>
    ) {
        operations.chunked(450).forEach { chunk ->
            val batch = firestore.batch()
            chunk.forEach { operation -> operation(batch) }
            batch.commit().await()
        }
    }
}
