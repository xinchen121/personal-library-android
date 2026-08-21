package com.xinchen.personallibrary.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
interface LibraryDao {
    @Query("SELECT * FROM books ORDER BY updatedAt DESC")
    fun observeBooks(): Flow<List<BookEntity>>

    @Query("SELECT * FROM thoughts ORDER BY createdAt DESC")
    fun observeThoughts(): Flow<List<ThoughtEntity>>

    @Query("SELECT * FROM highlights WHERE bookId = :bookId ORDER BY chapterUid, createdAt")
    suspend fun getHighlights(bookId: String): List<HighlightEntity>

    @Query("SELECT * FROM reflections WHERE bookId = :bookId ORDER BY createdAt")
    suspend fun getReflections(bookId: String): List<ReflectionEntity>

    @Query("SELECT * FROM highlights")
    suspend fun getAllHighlights(): List<HighlightEntity>

    @Query("SELECT * FROM reflections")
    suspend fun getAllReflections(): List<ReflectionEntity>

    @Query("SELECT * FROM thoughts")
    suspend fun getAllThoughts(): List<ThoughtEntity>

    @Query("SELECT * FROM books")
    suspend fun getAllBooks(): List<BookEntity>

    @Query("SELECT COUNT(*) FROM analysis_chunks")
    fun observeAnalysisChunkCount(): Flow<Int>

    @Query("SELECT * FROM analysis_chunks WHERE normalizedContent LIKE '%' || :query || '%' OR bookTitle LIKE '%' || :query || '%' OR chapterTitle LIKE '%' || :query || '%' ORDER BY createdAt DESC LIMIT :limit")
    suspend fun searchAnalysisChunks(query: String, limit: Int = 30): List<AnalysisChunkEntity>

    @Insert
    suspend fun insertAnalysisChunk(item: AnalysisChunkEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAnalysisFts(item: AnalysisChunkFts)

    @Query("DELETE FROM analysis_chunks")
    suspend fun clearAnalysisChunks()

    @Query("DELETE FROM analysis_chunks_fts")
    suspend fun clearAnalysisFts()

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertBooks(items: List<BookEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertHighlights(items: List<HighlightEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertReflections(items: List<ReflectionEntity>)

    @Insert
    suspend fun insertThought(item: ThoughtEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun putSyncState(item: SyncStateEntity)

    @Query("SELECT value FROM sync_state WHERE `key` = :key")
    suspend fun getSyncState(key: String): String?

    @Transaction
    suspend fun saveWeReadBook(book: BookEntity, highlights: List<HighlightEntity>, reflections: List<ReflectionEntity>) {
        upsertBooks(listOf(book)); upsertHighlights(highlights); upsertReflections(reflections)
    }

    @Transaction
    suspend fun replaceAnalysisChunks(items: List<AnalysisChunkEntity>) {
        clearAnalysisFts(); clearAnalysisChunks()
        items.forEach { item ->
            val rowId = insertAnalysisChunk(item)
            insertAnalysisFts(AnalysisChunkFts(rowId.toInt(), item.content, item.bookTitle, item.chapterTitle))
        }
    }
}
