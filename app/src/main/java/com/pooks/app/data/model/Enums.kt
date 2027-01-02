package com.pooks.app.data.model

enum class BookFormat(val mimeType: String, val extension: String) {
    EPUB("application/epub+zip", "epub"),
    PDF("application/pdf", "pdf")
}

enum class BookSource(val displayName: String) {
    LOCAL("Imported file"),
    GOOGLE_BOOKS("Google Books"),
    OPEN_LIBRARY("Open Library"),
    GUTENBERG("Project Gutenberg"),
    STANDARD_EBOOKS("Standard Ebooks"),
    WIKISOURCE("Wikisource"),
    INTERNET_ARCHIVE("Internet Archive")
}

enum class SortOrder(val displayName: String) {
    CUSTOM("Custom order"),
    RECENTLY_READ("Recently read"),
    RECENTLY_ADDED("Recently added"),
    TITLE("Title"),
    AUTHOR("Author")
}

enum class ThemeMode(val displayName: String) {
    LIGHT("Light"),
    NIGHT("Night"),
    SYSTEM("System")
}

enum class BookGenre(val displayName: String, val apiQuery: String) {
    FICTION("Fiction", "subject:fiction"),
    CLASSICS("Classics", "subject:classics"),
    FANTASY("Fantasy", "subject:fantasy"),
    SCI_FI("Sci-Fi", "subject:science fiction"),
    MYSTERY("Mystery", "subject:mystery"),
    ROMANCE("Romance", "subject:romance"),
    ADVENTURE("Adventure", "subject:adventure"),
    HISTORY("History", "subject:history"),
    BIOGRAPHY("Biography", "subject:biography"),
    POETRY("Poetry", "subject:poetry"),
    PHILOSOPHY("Philosophy", "subject:philosophy"),
    SELF_HELP("Self-help", "subject:self-help"),
    CHILDREN("Children", "subject:juvenile fiction")
}

enum class DownloadStatus {
    NONE,
    QUEUED,
    DOWNLOADING,
    PAUSED,
    COMPLETED,
    FAILED
}

enum class ReaderScrollMode {
    PAGINATED,
    CONTINUOUS
}

enum class EpubTheme {
    LIGHT,
    NIGHT,
    SEPIA
}
