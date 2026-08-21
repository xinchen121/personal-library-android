package com.xinchen.personallibrary.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(entities = [BookEntity::class, HighlightEntity::class, ReflectionEntity::class, ThoughtEntity::class, SyncStateEntity::class, AnalysisChunkEntity::class, AnalysisChunkFts::class], version = 2, exportSchema = true)
abstract class AppDatabase : RoomDatabase() {
    abstract fun libraryDao(): LibraryDao

    companion object {
        @Volatile private var instance: AppDatabase? = null
        fun get(context: Context): AppDatabase = instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(context.applicationContext, AppDatabase::class.java, "xinchen-library.db").addMigrations(MIGRATION_1_2).build().also { instance = it }
        }

        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE TABLE IF NOT EXISTS `analysis_chunks` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `sourceType` TEXT NOT NULL, `sourceId` TEXT NOT NULL, `bookId` TEXT, `bookTitle` TEXT NOT NULL, `chapterTitle` TEXT NOT NULL, `content` TEXT NOT NULL, `normalizedContent` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, `embedding` BLOB, `embeddingModel` TEXT)")
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_analysis_chunks_sourceType_sourceId` ON `analysis_chunks` (`sourceType`, `sourceId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_analysis_chunks_bookId` ON `analysis_chunks` (`bookId`)")
                db.execSQL("CREATE VIRTUAL TABLE IF NOT EXISTS `analysis_chunks_fts` USING FTS4(`content` TEXT NOT NULL, `bookTitle` TEXT NOT NULL, `chapterTitle` TEXT NOT NULL)")
            }
        }
    }
}
