package com.pooks.app.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.pooks.app.data.model.CachedBookInfoEntity

@Dao
interface CacheDao {
    @Query("SELECT * FROM cached_book_info WHERE id = :id LIMIT 1")
    suspend fun getCachedBookInfo(id: String): CachedBookInfoEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun saveCachedBookInfo(entry: CachedBookInfoEntity)

    @Query("DELETE FROM cached_book_info")
    suspend fun clearCache()

    @Query("SELECT COALESCE(SUM(LENGTH(payloadJson)), 0) FROM cached_book_info")
    suspend fun getCacheSizeBytes(): Long
}
