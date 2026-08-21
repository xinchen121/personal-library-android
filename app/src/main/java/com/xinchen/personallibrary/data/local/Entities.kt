package com.xinchen.personallibrary.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "books", indices = [Index("source")])
data class BookEntity(
    @PrimaryKey val id: String,
    val source: String,
    val title: String,
    val author: String = "",
    val coverUrl: String? = null,
    val localUri: String? = null,
    val readingProgress: Float = 0f,
    val highlightCount: Int = 0,
    val reflectionCount: Int = 0,
    val bookmarkCount: Int = 0,
    val updatedAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "highlights", indices = [Index("bookId")])
data class HighlightEntity(
    @PrimaryKey val id: String,
    val bookId: String,
    val chapterUid: Long?,
    val chapterTitle: String,
    val text: String,
    val range: String?,
    val colorStyle: Int,
    val createdAt: Long,
)

@Entity(tableName = "reflections", indices = [Index("bookId"), Index("highlightRange")])
data class ReflectionEntity(
    @PrimaryKey val id: String,
    val bookId: String,
    val chapterUid: Long?,
    val chapterTitle: String,
    val content: String,
    val highlightText: String?,
    val highlightRange: String?,
    val createdAt: Long,
)

@Entity(tableName = "thoughts")
data class ThoughtEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val content: String,
    val source: String,
    val mood: String,
    val createdAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "sync_state")
data class SyncStateEntity(@PrimaryKey val key: String, val value: String, val updatedAt: Long = System.currentTimeMillis())
