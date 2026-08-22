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

    @Query("SELECT COUNT(*) FROM analysis_chunks")
    suspend fun getAnalysisChunkCount(): Int

    @Query("SELECT * FROM analysis_chunks")
    suspend fun getAllAnalysisChunks(): List<AnalysisChunkEntity>

    @Query("SELECT COUNT(*) FROM analysis_chunks WHERE embedding IS NOT NULL AND embeddingModel = :model")
    fun observeEmbeddedChunkCount(model: String): Flow<Int>

    @Query("SELECT * FROM analysis_chunks WHERE embedding IS NULL OR embeddingModel != :model ORDER BY id LIMIT :limit")
    suspend fun getChunksNeedingEmbedding(model: String, limit: Int): List<AnalysisChunkEntity>

    @Query("UPDATE analysis_chunks SET embedding = :embedding, embeddingModel = :model WHERE id = :id")
    suspend fun updateEmbedding(id: Long, embedding: ByteArray, model: String): Int

    @Query("SELECT COUNT(*) FROM analysis_chunks WHERE embedding IS NOT NULL AND embeddingModel = :model")
    suspend fun getEmbeddedChunkCount(model: String): Int

    @Query("SELECT * FROM analysis_chunks WHERE embedding IS NOT NULL AND embeddingModel = :model")
    suspend fun getEmbeddedChunks(model: String): List<AnalysisChunkEntity>

    @Query("SELECT * FROM analysis_chunks WHERE normalizedContent LIKE '%' || :query || '%' OR bookTitle LIKE '%' || :query || '%' OR chapterTitle LIKE '%' || :query || '%' ORDER BY createdAt DESC LIMIT :limit")
    suspend fun searchAnalysisChunks(query: String, limit: Int = 30): List<AnalysisChunkEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAnalysisChunk(item: AnalysisChunkEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAnalysisFts(item: AnalysisChunkFts)

    @Query("DELETE FROM analysis_chunks")
    suspend fun clearAnalysisChunks()

    @Query("DELETE FROM analysis_chunks_fts")
    suspend fun clearAnalysisFts()

    @Query("DELETE FROM analysis_chunks WHERE id IN (:ids)")
    suspend fun deleteAnalysisChunks(ids: List<Long>)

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
    suspend fun mergeAnalysisChunks(items: List<AnalysisChunkEntity>) {
        val existing = getAllAnalysisChunks().associateBy { it.sourceType to it.sourceId }
        val incomingKeys = items.mapTo(hashSetOf()) { it.sourceType to it.sourceId }
        val obsoleteIds = existing
            .filterKeys { it !in incomingKeys }
            .values
            .map(AnalysisChunkEntity::id)
        if (obsoleteIds.isNotEmpty()) deleteAnalysisChunks(obsoleteIds)

        val merged = items.map { incoming ->
            val previous = existing[incoming.sourceType to incoming.sourceId]
            when {
                previous == null -> incoming
                previous.normalizedContent == incoming.normalizedContent -> incoming.copy(
                    id = previous.id,
                    embedding = previous.embedding,
                    embeddingModel = previous.embeddingModel,
                )
                else -> incoming.copy(id = previous.id)
            }
        }
        val stored = merged.map { item -> item.copy(id = insertAnalysisChunk(item)) }

        // FTS is lightweight and contains no vectors. Rebuilding it keeps row IDs aligned
        // while the analysis rows and their embeddings remain intact.
        clearAnalysisFts()
        stored.forEach { item ->
            insertAnalysisFts(AnalysisChunkFts(item.id.toInt(), item.content, item.bookTitle, item.chapterTitle))
        }
    }
}
