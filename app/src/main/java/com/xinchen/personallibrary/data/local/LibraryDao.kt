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
}
