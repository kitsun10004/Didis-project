package com.pooks.app.data.model

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Fts4
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "books",
    indices = [
        Index("isbn"),
        Index("contentHash"),
        Index("shelfOrder"),
        Index("lastOpenedAt")
    ]
)
data class BookEntity(
    @PrimaryKey val id: String,
    val title: String,
    val author: String,
    val isbn: String? = null,
    val contentHash: String? = null,
    val googleBooksId: String? = null,
    val openLibraryKey: String? = null,
    val googleBooksUrl: String? = null,
    val description: String? = null,
    val publishedYear: String? = null,
    val pageCount: Int? = null,
    val language: String? = null,
    val rating: Float? = null,
    val categoriesCsv: String? = null,
    val coverUrl: String? = null,
    val localCoverPath: String? = null,
    val dominantColor: Int? = null,
    val localFilePath: String? = null,
    val format: String = BookFormat.EPUB.name,
    val source: String = BookSource.LOCAL.name,
    val downloadStatus: String = DownloadStatus.NONE.name,
    val downloadProgress: Int = 0,
    val downloadError: String? = null,
    val workManagerId: String? = null,
    val fileSizeBytes: Long = 0L,
    val shelfOrder: Int = 0,
    val progressPercent: Float = 0f,
    val lastLocatorJson: String? = null,
    val lastReadAt: Long = 0L,
    val lastOpenedAt: Long = 0L,
    val addedAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val onShelf: Boolean = true,
    val syncedAt: Long = 0L
) {
    val bookFormat: BookFormat
        get() = BookFormat.entries.firstOrNull { it.name == format } ?: BookFormat.EPUB

    val bookSource: BookSource
        get() = BookSource.entries.firstOrNull { it.name == source } ?: BookSource.LOCAL

    val dlStatus: DownloadStatus
        get() = DownloadStatus.entries.firstOrNull { it.name == downloadStatus } ?: DownloadStatus.NONE

    val categories: List<String>
        get() = categoriesCsv
            ?.split("|")
            ?.map { it.trim() }
            ?.filter { it.isNotEmpty() }
            ?: emptyList()

    val isDownloaded: Boolean
        get() = !localFilePath.isNullOrBlank()
}

@Entity(
    tableName = "bookmarks",
    indices = [Index("bookId")]
)
data class BookmarkEntity(
    @PrimaryKey val id: String,
    val bookId: String,
    val title: String,
    val locatorJson: String,
    val progressPercent: Float,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "highlights",
    indices = [Index("bookId")]
)
data class HighlightEntity(
    @PrimaryKey val id: String,
    val bookId: String,
    val locatorJson: String,
    val selectedText: String,
    val note: String? = null,
    val colorHex: String = "#A7C7E7",
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "cached_book_info")
data class CachedBookInfoEntity(
    @PrimaryKey val id: String,
    val payloadJson: String,
    val cachedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "gutenberg_catalog")
data class GutenbergEntryEntity(
    @PrimaryKey val gutenbergId: Int,
    val title: String,
    val authors: String,
    val language: String,
    val subjects: String,
    val bookshelves: String,
    val issuedDate: String? = null
)

@Fts4(contentEntity = GutenbergEntryEntity::class)
@Entity(tableName = "gutenberg_catalog_fts")
data class GutenbergFtsEntity(
    @ColumnInfo(name = "title") val title: String,
    @ColumnInfo(name = "authors") val authors: String,
    @ColumnInfo(name = "subjects") val subjects: String,
    @ColumnInfo(name = "bookshelves") val bookshelves: String
)

// Transient discovery & UI models
data class DownloadOption(
    val id: String,
    val source: BookSource,
    val format: BookFormat,
    val downloadUrl: String,
    val title: String,
    val author: String,
    val language: String?
)

data class BookDetail(
    val id: String,
    val title: String,
    val author: String,
    val isbn: String? = null,
    val googleBooksId: String? = null,
    val openLibraryKey: String? = null,
    val googleBooksUrl: String? = null,
    val description: String? = null,
    val publishedYear: String? = null,
    val pageCount: Int? = null,
    val language: String? = null,
    val rating: Float? = null,
    val categories: List<String> = emptyList(),
    val coverUrl: String? = null,
    val localCoverPath: String? = null,
    val dominantColor: Int? = null,
    val source: BookSource = BookSource.OPEN_LIBRARY,
    val downloadOptions: List<DownloadOption> = emptyList(),
    val moreByAuthor: List<DiscoveryBook> = emptyList()
)

data class DiscoveryBook(
    val id: String,
    val title: String,
    val author: String,
    val isbn: String? = null,
    val googleBooksId: String? = null,
    val openLibraryKey: String? = null,
    val googleBooksUrl: String? = null,
    val publishedYear: String? = null,
    val pageCount: Int? = null,
    val language: String? = null,
    val rating: Float? = null,
    val description: String? = null,
    val categories: List<String> = emptyList(),
    val coverUrl: String? = null,
    val source: BookSource = BookSource.OPEN_LIBRARY,
    val hasFreeDownload: Boolean = false,
    val onShelf: Boolean = false
)

data class ReaderSettings(
    val epubFontFamily: String = "Inter",
    val epubFontSize: Double = 1.0,
    val epubLineHeight: Double = 1.5,
    val epubMargin: Double = 1.0,
    val epubTheme: EpubTheme = EpubTheme.LIGHT,
    val epubScrollMode: ReaderScrollMode = ReaderScrollMode.PAGINATED,
    val pdfScrollMode: ReaderScrollMode = ReaderScrollMode.PAGINATED,
    val pdfFitToWidth: Boolean = true,
    val pdfDimMode: Boolean = false,
    val brightness: Float = -1f, // -1 means follow system
    val keepScreenOn: Boolean = false,
    val ttsSpeed: Float = 1.0f
)

data class AppPreferences(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val wifiOnlyDownloads: Boolean = false,
    val reduceAnimations: Boolean = false,
    val sortOrder: SortOrder = SortOrder.CUSTOM,
    val guestMode: Boolean = false,
    val hasSeenLogin: Boolean = false,
    val lastGutenbergSyncAt: Long = 0L,
    val readerSettings: ReaderSettings = ReaderSettings()
)
