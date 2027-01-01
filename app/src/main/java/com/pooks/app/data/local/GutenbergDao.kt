package com.pooks.app.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.pooks.app.data.model.GutenbergEntryEntity

@Dao
interface GutenbergDao {
    @Query("SELECT COUNT(*) FROM gutenberg_catalog")
    suspend fun count(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertBatch(entries: List<GutenbergEntryEntity>)

    @Query("DELETE FROM gutenberg_catalog")
    suspend fun clearAll()

    @Query("""
        SELECT g.* FROM gutenberg_catalog g
        JOIN gutenberg_catalog_fts fts ON g.rowid = fts.rowid
        WHERE gutenberg_catalog_fts MATCH :ftsQuery
        LIMIT :limit
    """)
    suspend fun searchFts(ftsQuery: String, limit: Int = 40): List<GutenbergEntryEntity>

    @Query("""
        SELECT * FROM gutenberg_catalog
        WHERE lower(title) LIKE '%' || lower(:title) || '%'
        AND (:language IS NULL OR :language = '' OR lower(language) = lower(:language))
        LIMIT :limit
    """)
    suspend fun findByTitleAndLanguage(
        title: String,
        language: String?,
        limit: Int = 20
    ): List<GutenbergEntryEntity>

    @Query("SELECT * FROM gutenberg_catalog ORDER BY gutenbergId ASC LIMIT :limit OFFSET :offset")
    suspend fun getPaged(limit: Int, offset: Int): List<GutenbergEntryEntity>
}
