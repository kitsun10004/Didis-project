package com.pooks.app.data.repository

import com.pooks.app.data.local.CacheDao
import com.pooks.app.data.model.BookDetail
import com.pooks.app.data.model.BookFormat
import com.pooks.app.data.model.BookGenre
import com.pooks.app.data.model.BookSource
import com.pooks.app.data.model.CachedBookInfoEntity
import com.pooks.app.data.model.DiscoveryBook
import com.pooks.app.data.model.DownloadOption
import com.pooks.app.data.remote.OpenLibraryApi
import com.pooks.app.data.remote.InternetArchiveApi
import com.pooks.app.data.remote.InternetArchivePdfResolver
import com.pooks.app.data.remote.StandardEbooksClient
import com.pooks.app.data.remote.WikisourceApi
import com.pooks.app.data.remote.WikisourceExport
import com.pooks.app.data.remote.openLibraryCoverUrl
import com.pooks.app.util.BookUtils
import com.squareup.moshi.Moshi
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

class DiscoveryRepository(
    private val openLibraryApi: OpenLibraryApi,
    private val wikisourceApi: WikisourceApi,
    private val internetArchiveApi: InternetArchiveApi,
    private val standardEbooksClient: StandardEbooksClient,
    private val gutenbergRepository: GutenbergCatalogRepository,
    private val cacheDao: CacheDao,
    private val libraryRepository: LibraryRepository,
    private val moshi: Moshi
) {
    private val detailAdapter = moshi.adapter(CachedBookDetailDto::class.java)

    suspend fun getPopularBooks(
        genre: BookGenre? = null,
        page: Int = 0,
        pageSize: Int = 32,
        freeOnly: Boolean = false
    ): Result<List<DiscoveryBook>> = withContext(Dispatchers.IO) {
        try {
            val shelfIds = libraryRepository.getAllBooksOnce()
                .filter { it.onShelf }
                .flatMap { listOfNotNull(it.id, it.openLibraryKey, it.isbn) }
                .toSet()

            // Gutendex is the primary catalogue; Open Library is the fallback.
            val pgResult = cancellableRunCatching {
                gutenbergRepository.search(
                    query = null,
                    topic = genre?.apiQuery?.substringAfter("subject:") ?: "classics",
                    page = page,
                    pageSize = pageSize,
                    sort = "popular"
                )
            }
            val pg = pgResult.getOrNull().orEmpty()
            if (pg.isNotEmpty() || freeOnly) {
                return@withContext Result.success(
                    pg.map { entry ->
                        DiscoveryBook(
                            id = "pg_${entry.gutenbergId}",
                            title = entry.title,
                            author = entry.authors,
                            publishedYear = entry.issuedDate?.take(4),
                            language = entry.language,
                            categories = entry.subjects.split(";").map { it.trim() }.filter { it.isNotEmpty() }.take(3),
                            coverUrl = "https://www.gutenberg.org/cache/epub/${entry.gutenbergId}/pg${entry.gutenbergId}.cover.medium.jpg",
                            source = BookSource.GUTENBERG,
                            hasFreeDownload = false,
                            onShelf = shelfIds.contains("pg_${entry.gutenbergId}")
                        )
                    }
                )
            }

            // Open Library subject rankings (no API key required)
            val subjectKey = genre?.let {
                when (it) {
                    BookGenre.SCI_FI -> "science_fiction"
                    BookGenre.SELF_HELP -> "self-help"
                    BookGenre.CHILDREN -> "children"
                    else -> it.name.lowercase()
                }
            } ?: "bestsellers"

            val olBooks = cancellableRunCatching {
                val resp = openLibraryApi.getSubjectWorks(subjectKey, limit = pageSize, offset = page * pageSize)
                resp.works.orEmpty().mapNotNull { work ->
                    val title = work.title?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                    val workId = work.key?.substringAfterLast("/") ?: return@mapNotNull null
                    val author = work.authors?.mapNotNull { it.name }?.joinToString(", ").orEmpty().ifEmpty { "Unknown" }
                    val id = "ol_$workId"
                    DiscoveryBook(
                        id = id,
                        title = title,
                        author = author,
                        openLibraryKey = work.key,
                        publishedYear = work.firstPublishYear?.toString(),
                        categories = work.subject?.take(3).orEmpty(),
                        coverUrl = openLibraryCoverUrl(work.coverId, "M"),
                        source = BookSource.OPEN_LIBRARY,
                        hasFreeDownload = !work.ia.isNullOrBlank(),
                        onShelf = shelfIds.contains(id) || (work.key != null && shelfIds.contains(work.key))
                    )
                }
            }.getOrDefault(emptyList())

            if (olBooks.isNotEmpty()) {
                return@withContext Result.success(olBooks)
            }

            val query = genre?.apiQuery ?: "subject:fiction"
            searchBooks(query, page = page, pageSize = pageSize, freeOnly = freeOnly)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun getAuthorsForGenre(genre: BookGenre, query: String = ""): Result<List<String>> =
        withContext(Dispatchers.IO) {
            try {
                if (query.isBlank()) {
                    val booksResult = getPopularBooks(genre = genre, page = 0, pageSize = 32, freeOnly = false)
                    val authors = booksResult.getOrNull().orEmpty()
                        .map { it.author.trim() }
                        .filter { it.isNotEmpty() && !it.equals("Unknown", ignoreCase = true) }
                        .distinctBy { AuthorNameMatcher.canonical(it) }
                        .take(24)
                    return@withContext Result.success(authors)
                }

                // Query author-specific endpoints directly. The old "author:... subject:..."
                // string was sent through the generic title-search path and was not interpreted
                // consistently by Gutendex or Open Library.
                val pgDeferred = async {
                    cancellableRunCatching {
                        gutenbergRepository.search(
                            query = query.trim(),
                            topic = genre.apiQuery.substringAfter("subject:").takeIf { it != genre.apiQuery },
                            page = 0,
                            pageSize = 32,
                            sort = "popular"
                        ).map { it.authors.trim() }
                            .filter { it.isNotEmpty() && AuthorNameMatcher.matches(query, it) }
                    }
                }
                val olDeferred = async {
                    cancellableRunCatching {
                        openLibraryApi.search(query = "author:${query.trim()}", page = 1, limit = 50)
                            .docs.orEmpty()
                            .flatMap { it.authorName.orEmpty() }
                            .filter { AuthorNameMatcher.matches(query, it) }
                    }
                }
                val pgResult = pgDeferred.await()
                val olResult = olDeferred.await()
                val authors = (olResult.getOrNull().orEmpty() + pgResult.getOrNull().orEmpty())
                    .map { it.trim() }
                    .filter { it.isNotEmpty() && !it.equals("Unknown", ignoreCase = true) }
                    .distinctBy { AuthorNameMatcher.canonical(it) }
                    .take(24)
                if (authors.isNotEmpty()) return@withContext Result.success(authors)

                val error = olResult.exceptionOrNull() ?: pgResult.exceptionOrNull()
                if (error != null) Result.failure(error) else Result.success(emptyList())
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    suspend fun searchBooks(
        query: String,
        page: Int = 0,
        pageSize: Int = 32,
        freeOnly: Boolean = false
    ): Result<List<DiscoveryBook>> = withContext(Dispatchers.IO) {
        val cleanQuery = query.trim()
        if (cleanQuery.isEmpty()) return@withContext Result.success(emptyList())
        val shelfBooks = libraryRepository.getAllBooksOnce().filter { it.onShelf }
        val shelfKeys = shelfBooks.flatMap { listOfNotNull(it.id, it.openLibraryKey, it.isbn) }.toSet()

        // Author selection is a distinct search mode. Do not treat the person's name
        // as an ordinary title query or stop after the first catalogue returns results.
        val authorMatch = Regex("(?i)^inauthor:\\s*\"?(.+?)\"?$").matchEntire(cleanQuery)
        if (authorMatch != null) {
            val person = authorMatch.groupValues[1].trim().trim('"')
            if (person.isBlank()) return@withContext Result.success(emptyList())
            fun matchesAuthor(value: String): Boolean = AuthorNameMatcher.matches(person, value)

            val pgDeferred = async {
                cancellableRunCatching {
                    gutenbergRepository.search(query = person, page = page, pageSize = pageSize)
                        .filter { matchesAuthor(it.authors) }
                        .map { entry ->
                            DiscoveryBook(
                                id = "pg_${entry.gutenbergId}",
                                title = entry.title,
                                author = entry.authors,
                                publishedYear = entry.issuedDate?.take(4),
                                language = entry.language,
                                categories = entry.subjects.split(";").map { it.trim() }.filter { it.isNotEmpty() }.take(3),
                                coverUrl = "https://www.gutenberg.org/cache/epub/${entry.gutenbergId}/pg${entry.gutenbergId}.cover.medium.jpg",
                                source = BookSource.GUTENBERG,
                                hasFreeDownload = false,
                                onShelf = shelfKeys.contains("pg_${entry.gutenbergId}")
                            )
                        }
                }
            }
            val olDeferred = async {
                if (freeOnly) Result.success(emptyList()) else cancellableRunCatching {
                    val response = openLibraryApi.search(
                        query = "author:$person",
                        page = page + 1,
                        limit = pageSize
                    )
                    response.docs.orEmpty().mapNotNull { doc ->
                        val authors = doc.authorName.orEmpty()
                        if (authors.none(::matchesAuthor)) return@mapNotNull null
                        val title = doc.title?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                        val workKey = doc.key ?: return@mapNotNull null
                        val id = "ol_${workKey.substringAfterLast('/')}"
                        val isbn = doc.isbn?.firstOrNull()
                        DiscoveryBook(
                            id = id,
                            title = title,
                            author = authors.joinToString(", ").ifBlank { "Unknown" },
                            isbn = isbn,
                            openLibraryKey = workKey,
                            publishedYear = doc.firstPublishYear?.toString(),
                            pageCount = doc.pagesMedian,
                            language = doc.language?.firstOrNull(),
                            rating = doc.ratingsAverage,
                            categories = doc.subject?.take(4).orEmpty(),
                            coverUrl = openLibraryCoverUrl(doc.coverId, "M"),
                            source = BookSource.OPEN_LIBRARY,
                            hasFreeDownload = !doc.ia.isNullOrEmpty(),
                            onShelf = shelfKeys.contains(id) ||
                                shelfKeys.contains(workKey) ||
                                (isbn != null && shelfKeys.contains(isbn))
                        )
                    }
                }
            }
            val pgResult = pgDeferred.await()
            val olResult = olDeferred.await()
            val combined = pgResult.getOrNull().orEmpty() + olResult.getOrNull().orEmpty()
            if (combined.isNotEmpty()) {
                return@withContext Result.success(combined.distinctBy { it.id })
            }
            val error = pgResult.exceptionOrNull() ?: olResult.exceptionOrNull()
            return@withContext if (error != null) Result.failure(error) else Result.success(emptyList())
        }

        if (freeOnly) {
            val pgResult = cancellableRunCatching {
                gutenbergRepository.search(
                    query = cleanQuery,
                    page = page,
                    pageSize = pageSize
                )
            }
            return@withContext pgResult.fold(
                onSuccess = { entries ->
                    Result.success(entries.map { entry ->
                        DiscoveryBook(
                            id = "pg_${entry.gutenbergId}",
                            title = entry.title,
                            author = entry.authors,
                            publishedYear = entry.issuedDate?.take(4),
                            language = entry.language,
                            categories = entry.subjects.split(";").map { it.trim() }.filter { it.isNotEmpty() }.take(3),
                            coverUrl = "https://www.gutenberg.org/cache/epub/${entry.gutenbergId}/pg${entry.gutenbergId}.cover.medium.jpg",
                            source = BookSource.GUTENBERG,
                            hasFreeDownload = false,
                            onShelf = shelfKeys.contains("pg_${entry.gutenbergId}")
                        )
                    })
                },
                onFailure = { error -> Result.failure(error) }
            )
        }

        // Search Gutendex first so Project Gutenberg is the primary catalogue.
        // Remove Open Library's inauthor: operator before sending the query to Gutendex.
        val gutendexQuery = cleanQuery
            .replace(Regex("(?i)inauthor:"), "")
            .replace("\"", "")
            .trim()
        val pgResult = cancellableRunCatching {
            gutenbergRepository.search(
                query = gutendexQuery,
                page = page,
                pageSize = pageSize
            )
        }
        val pgMatches = pgResult.getOrNull().orEmpty().map { entry ->
            DiscoveryBook(
                id = "pg_${entry.gutenbergId}",
                title = entry.title,
                author = entry.authors,
                publishedYear = entry.issuedDate?.take(4),
                language = entry.language,
                categories = entry.subjects.split(";").map { it.trim() }.filter { it.isNotEmpty() }.take(3),
                coverUrl = "https://www.gutenberg.org/cache/epub/${entry.gutenbergId}/pg${entry.gutenbergId}.cover.medium.jpg",
                source = BookSource.GUTENBERG,
                hasFreeDownload = false,
                onShelf = shelfKeys.contains("pg_${entry.gutenbergId}")
            )
        }
        if (pgMatches.isNotEmpty()) return@withContext Result.success(pgMatches)

        // Open Library is the secondary catalogue for titles outside Gutenberg.
        val olResult = cancellableRunCatching {
            val resp = openLibraryApi.search(
                query = cleanQuery,
                page = page + 1,
                limit = pageSize
            )
            resp.docs.orEmpty().mapNotNull { doc ->
                val title = doc.title?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                val workId = doc.key?.substringAfterLast("/") ?: return@mapNotNull null
                val id = "ol_$workId"
                val isbn = doc.isbn?.firstOrNull()
                DiscoveryBook(
                    id = id,
                    title = title,
                    author = doc.authorName?.joinToString(", ").orEmpty().ifEmpty { "Unknown" },
                    isbn = isbn,
                    openLibraryKey = doc.key,
                    publishedYear = doc.firstPublishYear?.toString(),
                    pageCount = doc.pagesMedian,
                    language = doc.language?.firstOrNull(),
                    rating = doc.ratingsAverage,
                    categories = doc.subject?.take(4).orEmpty(),
                    coverUrl = openLibraryCoverUrl(doc.coverId, "M"),
                    source = BookSource.OPEN_LIBRARY,
                    hasFreeDownload = !doc.ia.isNullOrEmpty(),
                    onShelf = shelfKeys.contains(id) ||
                        (doc.key != null && shelfKeys.contains(doc.key)) ||
                        (isbn != null && shelfKeys.contains(isbn))
                )
            }
        }
        val olList = olResult.getOrNull().orEmpty()
        if (olList.isNotEmpty()) return@withContext Result.success(olList)

        val err = pgResult.exceptionOrNull() ?: olResult.exceptionOrNull()
        if (err != null) Result.failure(err) else Result.success(emptyList())
    }

    suspend fun loadBookDetail(bookId: String, seed: DiscoveryBook? = null): Result<BookDetail> =
        withContext(Dispatchers.IO) {
            // Gutenberg search cards already contain enough metadata to render the
            // information page. Resolve them before touching Room so a slow local
            // query cannot turn a valid search result into a blank/error screen.
            if (bookId.startsWith("pg_")) {
                val fastDetail = fetchGutenbergDetail(bookId.removePrefix("pg_"), seed)
                    ?: return@withContext Result.failure(IllegalStateException("Invalid Gutenberg book ID"))
                withTimeoutOrNull(750L) {
                    cancellableRunCatching {
                        cacheDao.saveCachedBookInfo(
                            CachedBookInfoEntity(
                                fastDetail.id,
                                detailAdapter.toJson(CachedBookDetailDto.fromDomain(fastDetail))
                            )
                        )
                    }
                }
                return@withContext Result.success(fastDetail)
            }

            val local = libraryRepository.getBookById(bookId)
            val cachedJson = cacheDao.getCachedBookInfo(bookId)?.payloadJson
            val cachedDto = cachedJson?.let { cancellableRunCatching { detailAdapter.fromJson(it) }.getOrNull() }

            try {
                val baseDetail = when {
                    bookId.startsWith("ol_") -> fetchOpenLibraryDetail(bookId.removePrefix("ol_"), seed)
                    bookId.startsWith("pg_") -> fetchGutenbergDetail(bookId.removePrefix("pg_"), seed)
                    local != null -> BookDetail(
                        id = local.id,
                        title = local.title,
                        author = local.author,
                        isbn = local.isbn,
                        openLibraryKey = local.openLibraryKey,
                        description = local.description,
                        publishedYear = local.publishedYear,
                        pageCount = local.pageCount,
                        language = local.language,
                        rating = local.rating,
                        categories = local.categories,
                        coverUrl = local.coverUrl,
                        localCoverPath = local.localCoverPath,
                        dominantColor = local.dominantColor,
                        source = local.bookSource
                    )
                    seed != null -> BookDetail(
                        id = seed.id,
                        title = seed.title,
                        author = seed.author,
                        isbn = seed.isbn,
                        openLibraryKey = seed.openLibraryKey,
                        description = seed.description,
                        publishedYear = seed.publishedYear,
                        pageCount = seed.pageCount,
                        language = seed.language,
                        rating = seed.rating,
                        categories = seed.categories,
                        coverUrl = seed.coverUrl,
                        source = seed.source
                    )
                    else -> null
                } ?: cachedDto?.toDomain()
                    ?: return@withContext Result.failure(IllegalStateException("Book details not available"))

                // Gutenberg detail already has authoritative metadata and official formats.
                // Return it immediately instead of waiting for unrelated catalogue providers.
                if (bookId.startsWith("pg_") || baseDetail.source == BookSource.GUTENBERG) {
                    val fastDetail = baseDetail.copy(
                        downloadOptions = baseDetail.downloadOptions.distinctBy {
                            "${it.source}_${it.format}_${it.downloadUrl}"
                        }
                    )
                    cancellableRunCatching {
                        cacheDao.saveCachedBookInfo(
                            CachedBookInfoEntity(
                                fastDetail.id,
                                detailAdapter.toJson(CachedBookDetailDto.fromDomain(fastDetail))
                            )
                        )
                    }
                    return@withContext Result.success(fastDetail)
                }

                // For non-Gutenberg books, check Gutenberg first; it is the preferred free source.
                // Find reliable free download options across Gutenberg CSV FTS, Standard Ebooks OPDS, Wikisource
                val downloadOptions = coroutineScope {
                    val pgDeferred = async {
                        cancellableRunCatching {
                            gutenbergRepository.findMatchingDownloads(baseDetail.title, baseDetail.language)
                        }.getOrDefault(emptyList())
                            .filter {
                                BookUtils.matchesReliably(
                                    baseDetail.title, baseDetail.author, baseDetail.language,
                                    it.title, it.author, it.language
                                )
                            }
                    }
                    val seDeferred = async {
                        cancellableRunCatching { standardEbooksClient.fetchCatalog() }.getOrDefault(emptyList())
                            .filter {
                                BookUtils.matchesReliably(
                                    baseDetail.title, baseDetail.author, baseDetail.language,
                                    it.title, it.author, it.language
                                )
                            }
                    }
                    val wsDeferred = async {
                        cancellableRunCatching {
                            val lang = BookUtils.normalizeLanguage(baseDetail.language).ifEmpty { "en" }
                            val resp = wikisourceApi.searchPages(query = "${baseDetail.title} ${baseDetail.author}")
                            resp.query?.search.orEmpty().mapNotNull { item ->
                                if (!BookUtils.matchesReliably(
                                        baseDetail.title, baseDetail.author, baseDetail.language,
                                        item.title, baseDetail.author, lang
                                    )
                                ) return@mapNotNull null
                                listOf(
                                    DownloadOption(
                                        id = "ws_epub_${item.pageid}",
                                        source = BookSource.WIKISOURCE,
                                        format = BookFormat.EPUB,
                                        downloadUrl = WikisourceExport.buildDownloadUrl(item.title, "epub", lang),
                                        title = item.title,
                                        author = baseDetail.author,
                                        language = lang
                                    ),
                                    DownloadOption(
                                        id = "ws_pdf_${item.pageid}",
                                        source = BookSource.WIKISOURCE,
                                        format = BookFormat.PDF,
                                        downloadUrl = WikisourceExport.buildDownloadUrl(item.title, "pdf", lang),
                                        title = item.title,
                                        author = baseDetail.author,
                                        language = lang
                                    )
                                )
                            }.flatten()
                        }.getOrDefault(emptyList())
                    }
                    val moreDeferred = async {
                        if (baseDetail.author.isNotBlank() && !baseDetail.author.equals("Unknown", ignoreCase = true)) {
                            val firstAuthor = baseDetail.author.substringBefore(",").trim()
                            searchBooks("author:\"$firstAuthor\"", page = 0, pageSize = 10)
                                .getOrNull().orEmpty()
                                .filter { it.id != baseDetail.id && !it.title.equals(baseDetail.title, ignoreCase = true) }
                                .take(8)
                        } else emptyList()
                    }
                    val combinedDownloads = (baseDetail.downloadOptions + pgDeferred.await() + seDeferred.await() + wsDeferred.await())
                        .distinctBy { "${it.source}_${it.format}_${it.downloadUrl}" }
                    Pair(combinedDownloads, moreDeferred.await())
                }

                val enriched = baseDetail.copy(
                    downloadOptions = downloadOptions.first,
                    moreByAuthor = downloadOptions.second
                )

                cancellableRunCatching {
                    val json = detailAdapter.toJson(CachedBookDetailDto.fromDomain(enriched))
                    cacheDao.saveCachedBookInfo(CachedBookInfoEntity(enriched.id, json))
                }

                Result.success(enriched)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (cachedDto != null) return@withContext Result.success(cachedDto.toDomain())
                if (local != null) {
                    return@withContext Result.success(
                        BookDetail(
                            id = local.id,
                            title = local.title,
                            author = local.author,
                            isbn = local.isbn,
                            openLibraryKey = local.openLibraryKey,
                            description = local.description,
                            publishedYear = local.publishedYear,
                            pageCount = local.pageCount,
                            language = local.language,
                            rating = local.rating,
                            categories = local.categories,
                            coverUrl = local.coverUrl,
                            localCoverPath = local.localCoverPath,
                            dominantColor = local.dominantColor,
                            source = local.bookSource
                        )
                    )
                }
                Result.failure(e)
            }
        }

    private suspend fun fetchOpenLibraryDetail(workId: String, seed: DiscoveryBook?): BookDetail? {
        val work = cancellableRunCatching { openLibraryApi.getWorkDetail(workId) }.getOrNull()
        val coverId = work?.covers?.firstOrNull()
        return BookDetail(
            id = "ol_$workId",
            title = work?.title ?: seed?.title ?: "Untitled",
            author = seed?.author ?: "Unknown",
            isbn = seed?.isbn,
            openLibraryKey = work?.key ?: seed?.openLibraryKey ?: "/works/$workId",
            description = work?.descriptionText() ?: seed?.description,
            publishedYear = seed?.publishedYear,
            pageCount = seed?.pageCount,
            language = seed?.language,
            rating = seed?.rating,
            categories = work?.subjects?.take(5) ?: seed?.categories.orEmpty(),
            coverUrl = openLibraryCoverUrl(coverId, "L") ?: seed?.coverUrl,
            source = BookSource.OPEN_LIBRARY
        )
    }

    private suspend fun fetchGutenbergDetail(pgIdStr: String, seed: DiscoveryBook?): BookDetail? {
        val pgId = pgIdStr.toIntOrNull() ?: return null
        // Only formats explicitly advertised by Gutendex are offered. A missing
        // format URL means unavailable, not permission to guess a Gutenberg endpoint.
        val remote = withTimeoutOrNull(3_000L) { gutenbergRepository.getBook(pgId) }
        val dl = remote?.let(gutenbergRepository::downloadOptions).orEmpty()
        val author = remote?.authors?.joinToString(", ") { it.name }
            ?.takeIf { it.isNotBlank() } ?: seed?.author ?: "Unknown"
        // Gutenberg does not publish a PDF for every title. Search Internet Archive
        // only for an exact title/author match, and only offer files carrying an
        // explicit public-domain or Creative Commons licence.
        val archivePdfs = withTimeoutOrNull(5_000L) {
            cancellableRunCatching {
                findOpenInternetArchivePdfs(
                    title = remote?.title?.takeIf { it.isNotBlank() } ?: seed?.title.orEmpty(),
                    author = author,
                    language = remote?.languages?.firstOrNull() ?: seed?.language
                )
            }.getOrDefault(emptyList())
        }.orEmpty()
        return BookDetail(
            id = "pg_$pgId",
            title = remote?.title?.takeIf { it.isNotBlank() } ?: seed?.title ?: "Project Gutenberg #$pgId",
            author = author,
            description = remote?.let(gutenbergRepository::description) ?: seed?.description,
            publishedYear = seed?.publishedYear,
            language = remote?.languages?.firstOrNull() ?: seed?.language ?: "en",
            categories = remote?.subjects?.take(5) ?: seed?.categories.orEmpty(),
            coverUrl = remote?.let(gutenbergRepository::coverUrl) ?: seed?.coverUrl
                ?: "https://www.gutenberg.org/cache/epub/$pgId/pg$pgId.cover.medium.jpg",
            source = BookSource.GUTENBERG,
            downloadOptions = (dl + archivePdfs).distinctBy { "${it.source}_${it.format}_${it.downloadUrl}" }
        )
    }

    private suspend fun findOpenInternetArchivePdfs(
        title: String,
        author: String,
        language: String?
    ): List<DownloadOption> {
        if (title.isBlank() || author.isBlank() || author.equals("Unknown", ignoreCase = true)) return emptyList()
        fun escape(value: String) = value.replace("\\", " ").replace("\"", " ").trim()
        val query = "title:\"${escape(title)}\" AND creator:\"${escape(author.substringBefore(',').trim())}\" AND mediatype:texts AND format:pdf AND (licenseurl:*publicdomain* OR licenseurl:*creativecommons.org*)"
        val candidates = internetArchiveApi.search(query = query, rows = 5).response?.docs.orEmpty()
        return candidates.mapNotNull { item ->
            if (item.identifier.isBlank() || !InternetArchivePdfResolver.isOpenLicense(item.licenseUrls)) return@mapNotNull null
            val creators = when (val raw = item.creator) {
                is String -> raw
                is List<*> -> raw.filterIsInstance<String>().joinToString(", ")
                else -> ""
            }.ifBlank { author }
            if (!BookUtils.matchesReliably(title, author, language, item.title, creators, language)) return@mapNotNull null
            val metadata = cancellableRunCatching {
                internetArchiveApi.getMetadata(item.identifier)
            }.getOrNull() ?: return@mapNotNull null
            val filename = InternetArchivePdfResolver.selectPdf(metadata.files) ?: return@mapNotNull null
            val url = InternetArchivePdfResolver.buildDownloadUrl(item.identifier, filename) ?: return@mapNotNull null
            DownloadOption(
                id = "ia_${item.identifier}_pdf",
                source = BookSource.INTERNET_ARCHIVE,
                format = BookFormat.PDF,
                downloadUrl = url,
                title = item.title,
                author = creators,
                language = language
            )
        }
    }
}

@com.squareup.moshi.JsonClass(generateAdapter = true)
data class CachedBookDetailDto(
    val id: String,
    val title: String,
    val author: String,
    val isbn: String? = null,
    val openLibraryKey: String? = null,
    val description: String? = null,
    val publishedYear: String? = null,
    val pageCount: Int? = null,
    val language: String? = null,
    val rating: Float? = null,
    val categories: List<String> = emptyList(),
    val coverUrl: String? = null,
    val source: String = BookSource.OPEN_LIBRARY.name
) {
    fun toDomain() = BookDetail(
        id = id,
        title = title,
        author = author,
        isbn = isbn,
        openLibraryKey = openLibraryKey,
        description = description,
        publishedYear = publishedYear,
        pageCount = pageCount,
        language = language,
        rating = rating,
        categories = categories,
        coverUrl = coverUrl,
        source = BookSource.entries.firstOrNull { it.name == source } ?: BookSource.OPEN_LIBRARY
    )

    companion object {
        fun fromDomain(d: BookDetail) = CachedBookDetailDto(
            id = d.id,
            title = d.title,
            author = d.author,
            isbn = d.isbn,
            openLibraryKey = d.openLibraryKey,
            description = d.description,
            publishedYear = d.publishedYear,
            pageCount = d.pageCount,
            language = d.language,
            rating = d.rating,
            categories = d.categories,
            coverUrl = d.coverUrl,
            source = d.source.name
        )
    }
}


private suspend fun <T> cancellableRunCatching(block: suspend () -> T): Result<T> =
    try {
        Result.success(block())
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (error: Exception) {
        Result.failure(error)
    }
