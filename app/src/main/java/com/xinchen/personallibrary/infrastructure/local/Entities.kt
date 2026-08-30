package com.xinchen.personallibrary.infrastructure.local

import androidx.room.Entity
import androidx.room.Fts4
import androidx.room.Index
import androidx.room.ColumnInfo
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
    @ColumnInfo(defaultValue = "''") val intro: String = "",
    @ColumnInfo(defaultValue = "''") val category: String = "",
    val deepLink: String? = null,
    @ColumnInfo(defaultValue = "'UNKNOWN'") val readingState: String = "UNKNOWN",
    @ColumnInfo(defaultValue = "0") val readUpdateTime: Long = 0,
    val updatedAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "recommendation_candidates", indices = [Index("updatedAt")])
data class RecommendationCandidateEntity(
    @PrimaryKey val id: String,
    val title: String,
    val author: String = "",
    val coverUrl: String? = null,
    val intro: String = "",
    val category: String = "",
    val deepLink: String? = null,
    val discoveryReason: String = "",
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

@Entity(tableName = "analysis_chunks", indices = [Index(value = ["sourceType", "sourceId"], unique = true), Index("bookId")])
data class AnalysisChunkEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val sourceType: String,
    val sourceId: String,
    val bookId: String?,
    val bookTitle: String,
    val chapterTitle: String,
    val content: String,
    val normalizedContent: String,
    val createdAt: Long,
    val embedding: ByteArray? = null,
    val embeddingModel: String? = null,
)

@Fts4
@Entity(tableName = "analysis_chunks_fts")
data class AnalysisChunkFts(
    @PrimaryKey @ColumnInfo(name = "rowid") val rowId: Int,
    val content: String,
    val bookTitle: String,
    val chapterTitle: String,
)

@Entity(tableName = "evidence_chunks", indices = [Index(value = ["sourceType", "sourceId"], unique = true), Index("bookId")])
data class EvidenceChunkEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val sourceType: String,
    val sourceId: String,
    val bookId: String?,
    val bookTitle: String,
    val chapterTitle: String,
    val content: String,
    val normalizedContent: String,
    val contentHash: String,
    val chunkVersion: String,
    val createdAt: Long,
)

@Entity(tableName = "cognitive_records", indices = [Index("layer"), Index("status"), Index("sourceType")])
data class CognitiveRecordEntity(
    @PrimaryKey val id: String,
    val layer: String,
    val content: String,
    val normalizedContent: String,
    val contentHash: String,
    val status: String,
    val authorType: String,
    val sourceType: String,
    val confidence: Float,
    val createdAt: Long,
    val updatedAt: Long = System.currentTimeMillis(),
    val deletedAt: Long? = null,
)

@Entity(tableName = "cognitive_evidence", primaryKeys = ["cognitiveRecordId", "evidenceChunkId"], indices = [Index("evidenceChunkId")])
data class CognitiveEvidenceEntity(
    val cognitiveRecordId: String,
    val evidenceChunkId: Long,
    val relationType: String = "SUPPORTS",
    val evidenceWeight: Float = 1f,
)

@Entity(tableName = "embedding_records", primaryKeys = ["ownerType", "ownerId", "modelName"], indices = [Index("modelName")])
data class EmbeddingRecordEntity(
    val ownerType: String,
    val ownerId: String,
    val modelName: String,
    val dimension: Int,
    val contentHash: String,
    val vector: ByteArray,
    val createdAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "conversations")
data class ConversationEntity(
    @PrimaryKey val id: String,
    val title: String,
    val createdAt: Long,
    val updatedAt: Long,
)

@Entity(tableName = "conversation_messages", indices = [Index("conversationId"), Index("role")])
data class ConversationMessageEntity(
    @PrimaryKey val id: String,
    val conversationId: String,
    val role: String,
    val content: String,
    val createdAt: Long,
)

@Entity(tableName = "conversation_summaries")
data class ConversationSummaryEntity(
    @PrimaryKey val conversationId: String,
    val title: String,
    val summary: String,
    val keyPoints: String,
    val openItems: String,
    val messageCount: Int,
    val createdAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "message_citations", primaryKeys = ["messageId", "citationId"], indices = [Index("messageId")])
data class MessageCitationEntity(
    val messageId: String,
    val citationId: String,
    val ownerType: String,
    val ownerId: String,
    val reason: String,
    val ordinal: Int,
    val bookTitle: String,
    val chapterTitle: String,
    val contentSnapshot: String,
)

data class MessageCitationView(
    val messageId: String,
    val citationId: String,
    val ownerType: String,
    val ownerId: String,
    val reason: String,
    val ordinal: Int,
    val bookTitle: String,
    val chapterTitle: String,
    val contentSnapshot: String,
)

@Entity(tableName = "message_answer_sections", primaryKeys = ["messageId", "sectionType", "ordinal"], indices = [Index("messageId")])
data class MessageAnswerSectionEntity(val messageId: String, val sectionType: String, val ordinal: Int, val content: String)

@Entity(tableName = "answer_section_citations", primaryKeys = ["messageId", "sectionType", "ordinal", "citationId"], indices = [Index("messageId")])
data class AnswerSectionCitationEntity(val messageId: String, val sectionType: String, val ordinal: Int, val citationId: String)

@Entity(tableName = "profile_claims", indices = [Index("layer"), Index("status")])
data class ProfileClaimEntity(
    @PrimaryKey val id: String,
    val statement: String,
    val layer: String,
    val status: String = "CONFIRMED",
    val confidence: Float,
    val contentHash: String,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "profile_evidence", primaryKeys = ["profileClaimId", "evidenceChunkId"], indices = [Index("evidenceChunkId")])
data class ProfileEvidenceEntity(val profileClaimId: String, val evidenceChunkId: Long)

@Entity(tableName = "profile_source_state")
data class ProfileSourceStateEntity(@PrimaryKey val evidenceChunkId: Long, val contentHash: String, val processedAt: Long = System.currentTimeMillis())

@Entity(tableName = "timeline_periods", indices = [Index("startAt"), Index("endAt")])
data class TimelinePeriodEntity(
    @PrimaryKey val id: String,
    val startAt: Long,
    val endAt: Long,
    val title: String,
    val dominantState: String,
    val summary: String,
    val confidence: Float,
    val topics: String,
    val generatedAt: Long = System.currentTimeMillis(),
    val userNarrative: String = "",
    val changeFromPrevious: String = "",
    val yearMonth: String = "",
    val coreTopic: String = "",
    val secondaryTopics: String = "",
    val evidenceQuality: String = "LEGACY",
    val evidenceCount: Int = 0,
)

@Entity(tableName = "timeline_findings", indices = [Index("periodId"), Index("layer"), Index("topic")])
data class TimelineFindingEntity(
    @PrimaryKey val id: String,
    val periodId: String,
    val topic: String,
    val layer: String,
    val content: String,
    val status: String,
    val confidence: Float,
)

@Entity(tableName = "timeline_evidence", primaryKeys = ["findingId", "evidenceChunkId"], indices = [Index("evidenceChunkId")])
data class TimelineEvidenceEntity(val findingId: String, val evidenceChunkId: Long)

@Entity(tableName = "viewpoint_changes", indices = [Index("topic"), Index("changeType")])
data class ViewpointChangeEntity(
    @PrimaryKey val id: String,
    val topic: String,
    val oldFindingId: String,
    val newFindingId: String,
    val oldYearMonth: String,
    val newYearMonth: String,
    val changeType: String,
    val reason: String = "",
    val createdAt: Long = System.currentTimeMillis(),
)

data class TopicFindingRow(
    val findingId: String,
    val topic: String,
    val layer: String,
    val content: String,
    val status: String,
    val yearMonth: String,
    val startAt: Long,
    val evidenceText: String?,
)

@Entity(
    tableName = "timeline_dark_line_entries",
    indices = [Index("lineId"), Index("yearMonth"), Index(value = ["lineId", "yearMonth"], unique = true)],
)
data class TimelineDarkLineEntryEntity(
    @PrimaryKey val id: String,
    val lineId: String,
    val yearMonth: String,
    val title: String,
    val narrative: String,
    val changeFromPrevious: String,
    val confidence: Float,
    val evidenceQuality: String,
    val evidenceCount: Int,
    val generatedAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "timeline_dark_line_findings", indices = [Index("entryId"), Index("layer")])
data class TimelineDarkLineFindingEntity(
    @PrimaryKey val id: String,
    val entryId: String,
    val layer: String,
    val content: String,
    val status: String,
    val confidence: Float,
)

@Entity(tableName = "timeline_dark_line_evidence", primaryKeys = ["findingId", "evidenceChunkId"], indices = [Index("evidenceChunkId")])
data class TimelineDarkLineEvidenceEntity(val findingId: String, val evidenceChunkId: Long)

@Entity(tableName = "recommendation_batches", indices = [Index("surface"), Index("expiresAt")])
data class RecommendationBatchEntity(
    @PrimaryKey val id: String,
    val surface: String,
    val contextHash: String,
    val profileVersion: String = "",
    val timelinePeriodId: String? = null,
    val algorithmVersion: String,
    val modelProvider: String? = null,
    val generatedAt: Long = System.currentTimeMillis(),
    val expiresAt: Long,
)

@Entity(tableName = "book_recommendations", indices = [Index("batchId"), Index("bookId"), Index("surface"), Index("status")])
data class BookRecommendationEntity(
    @PrimaryKey val id: String,
    val batchId: String,
    val bookId: String,
    val surface: String,
    val fitType: String,
    val score: Float,
    val reasonNow: String,
    val matchedTopics: String = "",
    val caveat: String = "",
    val ordinal: Int,
    val status: String = "ACTIVE",
    val createdAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "book_relations", primaryKeys = ["sourceBookId", "targetBookId", "relationType"], indices = [Index("sourceBookId"), Index("targetBookId"), Index("updatedAt")])
data class BookRelationEntity(
    val sourceBookId: String,
    val targetBookId: String,
    val relationType: String,
    val summary: String,
    val commonPoints: String = "",
    val conflictingPoints: String = "",
    val confidence: Float,
    val algorithmVersion: String,
    val updatedAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "recommendation_evidence", primaryKeys = ["targetType", "targetId", "evidenceType", "evidenceId"], indices = [Index("targetType", "targetId"), Index("evidenceType", "evidenceId")])
data class RecommendationEvidenceEntity(
    val targetType: String,
    val targetId: String,
    val evidenceType: String,
    val evidenceId: String,
    val reason: String,
    val ordinal: Int,
)

@Entity(tableName = "recommendation_feedback", indices = [Index("recommendationId"), Index("bookId"), Index("action")])
data class RecommendationFeedbackEntity(
    @PrimaryKey val id: String,
    val recommendationId: String? = null,
    val bookId: String,
    val action: String,
    val detail: String = "",
    val createdAt: Long = System.currentTimeMillis(),
)

data class TimelineEvidenceView(
    val findingId: String,
    val evidenceChunkId: Long,
    val content: String,
    val bookTitle: String,
    val chapterTitle: String,
    val createdAt: Long,
)

data class TimelineDarkLineEvidenceView(
    val findingId: String,
    val evidenceChunkId: Long,
    val content: String,
    val bookTitle: String,
    val chapterTitle: String,
    val createdAt: Long,
)

data class EmbeddingTarget(
    val ownerType: String,
    val ownerId: String,
    val content: String,
    val contentHash: String,
    val bookTitle: String,
    val chapterTitle: String,
    val layer: String,
    val status: String,
)

data class EmbeddedSearchItem(
    val ownerType: String,
    val ownerId: String,
    val content: String,
    val bookId: String,
    val bookTitle: String,
    val chapterTitle: String,
    val layer: String,
    val status: String,
    val vector: ByteArray,
)

data class LibraryStatsRow(
    val bookCount: Int,
    val booksWithNotes: Int,
    val highlightCount: Int,
    val reflectionCount: Int,
    val thoughtCount: Int,
)
