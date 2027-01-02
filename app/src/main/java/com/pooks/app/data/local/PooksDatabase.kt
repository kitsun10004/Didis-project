package com.pooks.app.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import com.pooks.app.data.model.BookEntity
import com.pooks.app.data.model.BookmarkEntity
import com.pooks.app.data.model.CachedBookInfoEntity
import com.pooks.app.data.model.GutenbergEntryEntity
import com.pooks.app.data.model.GutenbergFtsEntity
import com.pooks.app.data.model.HighlightEntity

@Database(
    entities = [
        BookEntity::class,
        BookmarkEntity::class,
        HighlightEntity::class,
        CachedBookInfoEntity::class,
        GutenbergEntryEntity::class,
        GutenbergFtsEntity::class
    ],
    version = 1,
    exportSchema = true
)
abstract class PooksDatabase : RoomDatabase() {
    abstract fun bookDao(): BookDao
    abstract fun annotationDao(): AnnotationDao
    abstract fun gutenbergDao(): GutenbergDao
    abstract fun cacheDao(): CacheDao

    companion object {
        @Volatile
        private var instance: PooksDatabase? = null

        fun getInstance(context: Context): PooksDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    PooksDatabase::class.java,
                    "pooks_library.db"
                )
                    // Destructive fallback is intentionally disabled to protect local library data.
                    .build()
                    .also { instance = it }
            }
        }
    }
}
