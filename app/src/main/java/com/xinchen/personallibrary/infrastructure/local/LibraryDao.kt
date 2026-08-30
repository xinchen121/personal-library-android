package com.xinchen.personallibrary.infrastructure.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
interface LibraryDao {
    @Query("SELECT * FROM recommendation_batches WHERE surface = :surface AND expiresAt > :now ORDER BY generatedAt DESC LIMIT 1")
    suspend fun getActiveRecommendationBatch(surface: String, now: Long = System.currentTimeMillis()): RecommendationBatchEntity?

    @Query("SELECT * FROM book_recommendations WHERE batchId = :batchId AND status = 'ACTIVE' ORDER BY ordinal")
    suspend fun getRecommendationsForBatch(batchId: String): List<BookRecommendationEntity>

    @Query("SELECT * FROM book_recommendations WHERE surface = :surface AND status = 'ACTIVE' ORDER BY createdAt DESC, ordinal")
    fun observeRecommendations(surface: String): Flow<List<BookRecommendationEntity>>

    @Query("SELECT * FROM book_relations WHERE sourceBookId = :bookId ORDER BY confidence DESC, updatedAt DESC")
    fun observeBookRelations(bookId: String): Flow<List<BookRelationEntity>>

    @Query("SELECT * FROM book_relations WHERE sourceBookId = :bookId ORDER BY confidence DESC, updatedAt DESC")
    suspend fun getBookRelations(bookId: String): List<BookRelationEntity>

    @Query("SELECT * FROM recommendation_evidence WHERE targetType = :targetType AND targetId = :targetId ORDER BY ordinal")
    suspend fun getRecommendationEvidence(targetType: String, targetId: String): List<RecommendationEvidenceEntity>

    @Query("SELECT * FROM recommendation_feedback WHERE bookId = :bookId ORDER BY createdAt DESC")
    suspend fun getRecommendationFeedback(bookId: String): List<RecommendationFeedbackEntity>

    @Query("SELECT * FROM recommendation_feedback ORDER BY createdAt DESC")
    suspend fun getAllRecommendationFeedback(): List<RecommendationFeedbackEntity>

    @Query("SELECT * FROM evidence_chunks WHERE bookId = :bookId ORDER BY createdAt DESC LIMIT :limit")
    suspend fun getEvidenceForBook(bookId: String, limit: Int = 40): List<EvidenceChunkEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertRecommendationBatch(item: RecommendationBatchEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertBookRecommendations(items: List<BookRecommendationEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertBookRelations(items: List<BookRelationEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertRecommendationEvidence(items: List<RecommendationEvidenceEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertRecommendationFeedback(item: RecommendationFeedbackEntity)

    @Query("UPDATE book_recommendations SET status = :status WHERE id = :id")
    suspend fun updateRecommendationStatus(id: String, status: String)

    @Query("UPDATE book_recommendations SET reasonNow = :reasonNow, caveat = :caveat, matchedTopics = :matchedTopics, fitType = :fitType, score = :score WHERE id = :id AND bookId = :bookId")
    suspend fun updateRecommendationExplanation(id: String, bookId: String, reasonNow: String, caveat: String, matchedTopics: String, fitType: String, score: Float)

    @Query("DELETE FROM book_recommendations WHERE surface = :surface")
    suspend fun clearRecommendations(surface: String)

    @Query("DELETE FROM book_relations WHERE sourceBookId = :bookId")
    suspend fun clearBookRelations(bookId: String)

    @Query("DELETE FROM recommendation_evidence WHERE targetType = 'BOOK_RELATION' AND targetId LIKE :targetPrefix || '%'")
    suspend fun clearBookRelationEvidence(targetPrefix: String)

    @Transaction
    suspend fun replaceRecommendations(batch: RecommendationBatchEntity, recommendations: List<BookRecommendationEntity>, evidence: List<RecommendationEvidenceEntity>) {
        clearRecommendations(batch.surface)
        upsertRecommendationBatch(batch)
        if (recommendations.isNotEmpty()) upsertBookRecommendations(recommendations)
        if (evidence.isNotEmpty()) upsertRecommendationEvidence(evidence)
    }

    @Transaction
    suspend fun replaceBookRelations(bookId: String, relations: List<BookRelationEntity>, evidence: List<RecommendationEvidenceEntity>) {
        clearBookRelations(bookId)
        clearBookRelationEvidence("$bookId|")
        if (relations.isNotEmpty()) upsertBookRelations(relations)
        if (evidence.isNotEmpty()) upsertRecommendationEvidence(evidence)
    }

    @Query("SELECT * FROM books ORDER BY updatedAt DESC")
    fun observeBooks(): Flow<List<BookEntity>>

    @Query("SELECT * FROM books WHERE id = :id LIMIT 1")
    suspend fun getBook(id: String): BookEntity?

    @Query("SELECT * FROM recommendation_candidates ORDER BY updatedAt DESC")
    fun observeRecommendationCandidates(): Flow<List<RecommendationCandidateEntity>>

    @Query("SELECT * FROM recommendation_candidates ORDER BY updatedAt DESC")
    suspend fun getRecommendationCandidates(): List<RecommendationCandidateEntity>

    @Query("SELECT * FROM thoughts ORDER BY createdAt DESC")
    fun observeThoughts(): Flow<List<ThoughtEntity>>

    @Query("SELECT createdAt FROM highlights UNION ALL SELECT createdAt FROM reflections UNION ALL SELECT CAST(createdAt / 1000 AS INTEGER) AS createdAt FROM thoughts")
    fun observeActivityTimestamps(): Flow<List<Long>>

    @Query("SELECT * FROM highlights WHERE bookId = :bookId ORDER BY chapterUid, createdAt")
    suspend fun getHighlights(bookId: String): List<HighlightEntity>

    @Query("SELECT * FROM reflections WHERE bookId = :bookId ORDER BY createdAt")
    suspend fun getReflections(bookId: String): List<ReflectionEntity>

    @Query("SELECT * FROM highlights")
    suspend fun getAllHighlights(): List<HighlightEntity>

    @Query("SELECT * FROM highlights ORDER BY createdAt DESC")
    fun observeAllHighlights(): Flow<List<HighlightEntity>>

    @Query("SELECT * FROM reflections")
    suspend fun getAllReflections(): List<ReflectionEntity>

    @Query("SELECT * FROM reflections ORDER BY createdAt DESC")
    fun observeAllReflections(): Flow<List<ReflectionEntity>>

    @Query("SELECT * FROM thoughts")
    suspend fun getAllThoughts(): List<ThoughtEntity>

    @Query("SELECT * FROM books")
    suspend fun getAllBooks(): List<BookEntity>

    @Query("""
        SELECT
            (SELECT COUNT(*) FROM books) AS bookCount,
            (SELECT COUNT(DISTINCT bookId) FROM (
                SELECT bookId FROM highlights
                UNION
                SELECT bookId FROM reflections
            )) AS booksWithNotes,
            (SELECT COUNT(*) FROM highlights) AS highlightCount,
            (SELECT COUNT(*) FROM reflections) AS reflectionCount,
            (SELECT COUNT(*) FROM thoughts) AS thoughtCount
    """)
    suspend fun getLibraryStats(): LibraryStatsRow

    @Query("SELECT * FROM evidence_chunks WHERE normalizedContent LIKE '%' || :query || '%' OR bookTitle LIKE '%' || :query || '%' OR chapterTitle LIKE '%' || :query || '%' ORDER BY createdAt DESC LIMIT :limit")
    suspend fun searchEvidenceByKeyword(query: String, limit: Int = 20): List<EvidenceChunkEntity>

    @Query("SELECT * FROM evidence_chunks WHERE sourceType = :sourceType AND sourceId LIKE :sourceIdPrefix || '%' ORDER BY id")
    suspend fun getEvidenceBySourcePrefix(sourceType: String, sourceIdPrefix: String): List<EvidenceChunkEntity>

    @Query("SELECT * FROM conversation_messages ORDER BY createdAt")
    suspend fun getAllConversationMessages(): List<ConversationMessageEntity>

    @Query("SELECT * FROM conversation_messages WHERE conversationId = :conversationId ORDER BY createdAt")
    suspend fun getConversationMessages(conversationId: String): List<ConversationMessageEntity>

    @Query("SELECT * FROM conversation_summaries")
    suspend fun getAllConversationSummaries(): List<ConversationSummaryEntity>

    @Query("SELECT * FROM conversation_summaries ORDER BY createdAt DESC LIMIT :limit")
    suspend fun getRecentConversationSummaries(limit: Int = 10): List<ConversationSummaryEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertConversationSummary(item: ConversationSummaryEntity)

    @Query("SELECT * FROM conversations WHERE id = :id LIMIT 1")
    suspend fun getConversation(id: String): ConversationEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertConversation(item: ConversationEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertConversationMessage(item: ConversationMessageEntity)

    @Query("SELECT * FROM conversation_messages ORDER BY createdAt DESC LIMIT :limit")
    suspend fun getRecentConversationMessages(limit: Int): List<ConversationMessageEntity>

    @Query("SELECT * FROM conversation_messages WHERE conversationId = :conversationId ORDER BY createdAt")
    fun observeConversationMessages(conversationId: String): Flow<List<ConversationMessageEntity>>

    @Query("SELECT c.* FROM message_citations c JOIN conversation_messages m ON m.id = c.messageId WHERE m.conversationId = :conversationId ORDER BY c.ordinal")
    fun observeMessageCitations(conversationId: String): Flow<List<MessageCitationView>>

    @Query("SELECT s.* FROM message_answer_sections s JOIN conversation_messages m ON m.id = s.messageId WHERE m.conversationId = :conversationId ORDER BY s.sectionType, s.ordinal")
    fun observeAnswerSections(conversationId: String): Flow<List<MessageAnswerSectionEntity>>

    @Query("SELECT c.* FROM answer_section_citations c JOIN conversation_messages m ON m.id = c.messageId WHERE m.conversationId = :conversationId ORDER BY c.sectionType, c.ordinal")
    fun observeAnswerSectionCitations(conversationId: String): Flow<List<AnswerSectionCitationEntity>>

    @Query("SELECT * FROM message_citations WHERE citationId = :citationId ORDER BY ordinal LIMIT 1")
    suspend fun getMessageCitation(citationId: String): MessageCitationEntity?

    @Query("SELECT * FROM evidence_chunks WHERE id = :id LIMIT 1")
    suspend fun getEvidenceChunk(id: Long): EvidenceChunkEntity?

    @Query("SELECT e.* FROM cognitive_evidence c JOIN evidence_chunks e ON e.id = c.evidenceChunkId WHERE c.cognitiveRecordId = :recordId ORDER BY e.createdAt")
    suspend fun getEvidenceForCognitive(recordId: String): List<EvidenceChunkEntity>

    @Query("SELECT e.* FROM profile_evidence p JOIN evidence_chunks e ON e.id = p.evidenceChunkId WHERE p.profileClaimId = :claimId ORDER BY e.createdAt")
    suspend fun getEvidenceForProfile(claimId: String): List<EvidenceChunkEntity>

    @Query("SELECT * FROM cognitive_records WHERE id = :id LIMIT 1")
    suspend fun getCognitiveRecord(id: String): CognitiveRecordEntity?

    @Query("SELECT * FROM profile_claims WHERE id = :id LIMIT 1")
    suspend fun getProfileClaim(id: String): ProfileClaimEntity?

    @Query("SELECT * FROM evidence_chunks")
    suspend fun getAllEvidenceChunks(): List<EvidenceChunkEntity>

    @Query("SELECT COUNT(*) FROM evidence_chunks")
    fun observeEvidenceChunkCount(): Flow<Int>

    @Query("SELECT COUNT(*) FROM evidence_chunks")
    suspend fun getEvidenceChunkCount(): Int

    @Query("SELECT e.* FROM evidence_chunks e LEFT JOIN profile_source_state s ON s.evidenceChunkId = e.id WHERE e.sourceType NOT IN ('tool_doc', 'conversation_summary', 'assistant_message', 'highlight') AND (s.evidenceChunkId IS NULL OR s.contentHash != e.contentHash) ORDER BY e.id LIMIT :limit")
    suspend fun getEvidenceNeedingProfile(limit: Int): List<EvidenceChunkEntity>

    @Query("SELECT * FROM evidence_chunks WHERE sourceType = 'tool_doc' AND (normalizedContent LIKE '%' || :query || '%' OR chapterTitle LIKE '%' || :query || '%') ORDER BY chapterTitle LIMIT :limit")
    suspend fun searchToolKnowledge(query: String, limit: Int = 10): List<EvidenceChunkEntity>

    @Query("SELECT * FROM profile_claims WHERE status != 'REJECTED' ORDER BY confidence DESC")
    suspend fun getActiveProfileClaims(): List<ProfileClaimEntity>

    @Query("SELECT * FROM profile_claims ORDER BY CASE status WHEN 'INFERRED' THEN 0 WHEN 'CONFIRMED' THEN 1 ELSE 2 END, updatedAt DESC")
    fun observeProfileClaims(): Flow<List<ProfileClaimEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertProfileClaim(item: ProfileClaimEntity)

    @Query("DELETE FROM profile_claims WHERE id = :id")
    suspend fun deleteProfileClaim(id: String)

    @Query("UPDATE profile_claims SET status = :status, updatedAt = :updatedAt WHERE id = :id")
    suspend fun updateProfileClaimStatus(id: String, status: String, updatedAt: Long = System.currentTimeMillis())

    @Query("DELETE FROM profile_evidence WHERE profileClaimId = :id")
    suspend fun deleteProfileEvidence(id: String)

    @Transaction
    suspend fun removeProfileClaim(id: String) {
        deleteEmbeddings("PROFILE", listOf(id))
        deleteProfileEvidence(id)
        deleteProfileClaim(id)
    }

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertProfileEvidence(items: List<ProfileEvidenceEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun markProfileSources(items: List<ProfileSourceStateEntity>)

    @Query("SELECT * FROM timeline_periods ORDER BY startAt")
    fun observeTimelinePeriods(): Flow<List<TimelinePeriodEntity>>

    @Query("SELECT * FROM timeline_findings")
    fun observeTimelineFindings(): Flow<List<TimelineFindingEntity>>

    @Query("SELECT t.findingId, e.id AS evidenceChunkId, e.content, e.bookTitle, e.chapterTitle, e.createdAt FROM timeline_evidence t JOIN evidence_chunks e ON e.id = t.evidenceChunkId")
    fun observeTimelineEvidence(): Flow<List<TimelineEvidenceView>>

    @Query("SELECT * FROM timeline_dark_line_entries ORDER BY lineId, yearMonth")
    fun observeTimelineDarkLineEntries(): Flow<List<TimelineDarkLineEntryEntity>>

    @Query("SELECT * FROM timeline_dark_line_entries ORDER BY yearMonth DESC, lineId LIMIT :limit")
    suspend fun getRecentTimelineDarkLineEntries(limit: Int = 20): List<TimelineDarkLineEntryEntity>

    @Query("SELECT COUNT(*) FROM timeline_dark_line_entries")
    suspend fun getTimelineDarkLineEntryCount(): Int

    @Query("SELECT * FROM timeline_dark_line_findings")
    fun observeTimelineDarkLineFindings(): Flow<List<TimelineDarkLineFindingEntity>>

    @Query("SELECT t.findingId, e.id AS evidenceChunkId, e.content, e.bookTitle, e.chapterTitle, e.createdAt FROM timeline_dark_line_evidence t JOIN evidence_chunks e ON e.id = t.evidenceChunkId")
    fun observeTimelineDarkLineEvidence(): Flow<List<TimelineDarkLineEvidenceView>>

    @Query("SELECT COUNT(*) FROM timeline_periods")
    suspend fun getTimelinePeriodCount(): Int

    @Query("SELECT * FROM timeline_periods ORDER BY startAt DESC LIMIT :limit")
    suspend fun getRecentTimelinePeriods(limit: Int = 10): List<TimelinePeriodEntity>

    @Query("SELECT * FROM timeline_findings WHERE periodId = :periodId ORDER BY confidence DESC LIMIT :limit")
    suspend fun getTimelineFindings(periodId: String, limit: Int = 24): List<TimelineFindingEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTimelinePeriods(items: List<TimelinePeriodEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTimelineFindings(items: List<TimelineFindingEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTimelineEvidence(items: List<TimelineEvidenceEntity>)

    @Query("DELETE FROM timeline_evidence")
    suspend fun clearTimelineEvidence()

    @Query("DELETE FROM timeline_findings")
    suspend fun clearTimelineFindings()

    @Query("DELETE FROM timeline_periods")
    suspend fun clearTimelinePeriods()

    @Query("SELECT f.id AS findingId, f.topic AS topic, f.layer AS layer, f.content AS content, f.status AS status, p.yearMonth AS yearMonth, p.startAt AS startAt, GROUP_CONCAT(ec.content, '\n') AS evidenceText FROM timeline_findings f JOIN timeline_periods p ON p.id = f.periodId LEFT JOIN timeline_evidence te ON te.findingId = f.id LEFT JOIN evidence_chunks ec ON ec.id = te.evidenceChunkId WHERE f.status != 'REJECTED' GROUP BY f.id ORDER BY p.startAt ASC, f.id ASC")
    suspend fun getTopicFindings(): List<TopicFindingRow>

    @Query("SELECT * FROM viewpoint_changes ORDER BY createdAt DESC")
    fun observeViewpointChanges(): Flow<List<ViewpointChangeEntity>>

    @Query("SELECT * FROM viewpoint_changes")
    suspend fun getViewpointChanges(): List<ViewpointChangeEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertViewpointChange(item: ViewpointChangeEntity)

    @Query("DELETE FROM viewpoint_changes WHERE id = :id")
    suspend fun deleteViewpointChange(id: String)

    @Transaction
    suspend fun replaceTimeline(periods: List<TimelinePeriodEntity>, findings: List<TimelineFindingEntity>, evidence: List<TimelineEvidenceEntity>) {
        clearTimelineEvidence()
        clearTimelineFindings()
        clearTimelinePeriods()
        if (periods.isNotEmpty()) insertTimelinePeriods(periods)
        if (findings.isNotEmpty()) insertTimelineFindings(findings)
        if (evidence.isNotEmpty()) insertTimelineEvidence(evidence)
    }

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTimelineDarkLineEntries(items: List<TimelineDarkLineEntryEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTimelineDarkLineFindings(items: List<TimelineDarkLineFindingEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTimelineDarkLineEvidence(items: List<TimelineDarkLineEvidenceEntity>)

    @Query("DELETE FROM timeline_dark_line_evidence")
    suspend fun clearTimelineDarkLineEvidence()

    @Query("DELETE FROM timeline_dark_line_findings")
    suspend fun clearTimelineDarkLineFindings()

    @Query("DELETE FROM timeline_dark_line_entries")
    suspend fun clearTimelineDarkLineEntries()

    @Transaction
    suspend fun replaceTimelineDarkLines(entries: List<TimelineDarkLineEntryEntity>, findings: List<TimelineDarkLineFindingEntity>, evidence: List<TimelineDarkLineEvidenceEntity>) {
        clearTimelineDarkLineEvidence()
        clearTimelineDarkLineFindings()
        clearTimelineDarkLineEntries()
        if (entries.isNotEmpty()) insertTimelineDarkLineEntries(entries)
        if (findings.isNotEmpty()) insertTimelineDarkLineFindings(findings)
        if (evidence.isNotEmpty()) insertTimelineDarkLineEvidence(evidence)
    }

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertEvidenceChunk(item: EvidenceChunkEntity): Long
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMessageCitations(items: List<MessageCitationEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAnswerSections(items: List<MessageAnswerSectionEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAnswerSectionCitations(items: List<AnswerSectionCitationEntity>)

    @Transaction
    suspend fun saveConversationExchange(conversation: ConversationEntity, userMessage: ConversationMessageEntity, assistantMessage: ConversationMessageEntity, citations: List<MessageCitationEntity>, sections: List<MessageAnswerSectionEntity>, sectionCitations: List<AnswerSectionCitationEntity>) {
        upsertConversation(conversation)
        upsertConversationMessage(userMessage)
        upsertConversationMessage(assistantMessage)
        if (citations.isNotEmpty()) upsertMessageCitations(citations)
        if (sections.isNotEmpty()) upsertAnswerSections(sections)
        if (sectionCitations.isNotEmpty()) upsertAnswerSectionCitations(sectionCitations)
    }

    @Query("DELETE FROM evidence_chunks WHERE id IN (:ids)")
    suspend fun deleteEvidenceChunks(ids: List<Long>)

    @Query("SELECT * FROM cognitive_records")
    suspend fun getAllCognitiveRecords(): List<CognitiveRecordEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCognitiveRecords(items: List<CognitiveRecordEntity>)

    @Query("DELETE FROM cognitive_records WHERE id IN (:ids)")
    suspend fun deleteCognitiveRecords(ids: List<String>)

    @Query("DELETE FROM cognitive_evidence")
    suspend fun clearCognitiveEvidence()

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCognitiveEvidence(items: List<CognitiveEvidenceEntity>)

    @Query("DELETE FROM embedding_records WHERE ownerType = :ownerType AND ownerId IN (:ownerIds)")
    suspend fun deleteEmbeddings(ownerType: String, ownerIds: List<String>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertEmbedding(item: EmbeddingRecordEntity)

    @Query("SELECT COUNT(*) FROM embedding_records WHERE modelName = :model")
    fun observeLayeredEmbeddingCount(model: String): Flow<Int>

    @Query("SELECT COUNT(*) FROM embedding_records WHERE modelName = :model")
    suspend fun getLayeredEmbeddingCount(model: String): Int

    @Query("""
        SELECT 'EVIDENCE' AS ownerType, CAST(e.id AS TEXT) AS ownerId, e.content AS content,
               e.contentHash AS contentHash, e.bookTitle AS bookTitle, e.chapterTitle AS chapterTitle,
               CASE WHEN e.sourceType = 'tool_doc' THEN 'TOOL' WHEN e.sourceType = 'timeline_finding' THEN 'TIMELINE' ELSE 'EVIDENCE' END AS layer, 'CONFIRMED' AS status
        FROM evidence_chunks e
        LEFT JOIN embedding_records v ON v.ownerType = 'EVIDENCE' AND v.ownerId = CAST(e.id AS TEXT) AND v.modelName = :model
        WHERE v.ownerId IS NULL OR v.contentHash != e.contentHash
        UNION ALL
        SELECT 'COGNITIVE' AS ownerType, c.id AS ownerId, c.content AS content,
               c.contentHash AS contentHash, '' AS bookTitle, '' AS chapterTitle,
               c.layer AS layer, c.status AS status
        FROM cognitive_records c
        LEFT JOIN embedding_records v ON v.ownerType = 'COGNITIVE' AND v.ownerId = c.id AND v.modelName = :model
        WHERE c.deletedAt IS NULL AND c.status != 'REJECTED' AND (v.ownerId IS NULL OR v.contentHash != c.contentHash)
        UNION ALL
        SELECT 'PROFILE' AS ownerType, p.id AS ownerId, p.statement AS content,
               p.contentHash AS contentHash, '' AS bookTitle, '' AS chapterTitle,
               'PROFILE' AS layer, p.status AS status
        FROM profile_claims p
        LEFT JOIN embedding_records v ON v.ownerType = 'PROFILE' AND v.ownerId = p.id AND v.modelName = :model
        WHERE p.status != 'REJECTED' AND (v.ownerId IS NULL OR v.contentHash != p.contentHash)
        LIMIT :limit
    """)
    suspend fun getTargetsNeedingEmbedding(model: String, limit: Int): List<EmbeddingTarget>

    @Query("""
        SELECT 'EVIDENCE' AS ownerType, CAST(e.id AS TEXT) AS ownerId, e.content AS content, COALESCE(e.bookId, '') AS bookId,
               e.bookTitle AS bookTitle, e.chapterTitle AS chapterTitle,
               CASE WHEN e.sourceType = 'tool_doc' THEN 'TOOL' WHEN e.sourceType = 'timeline_finding' THEN 'TIMELINE' ELSE 'EVIDENCE' END AS layer,
               'CONFIRMED' AS status, v.vector AS vector
        FROM evidence_chunks e
        JOIN embedding_records v ON v.ownerType = 'EVIDENCE' AND v.ownerId = CAST(e.id AS TEXT) AND v.modelName = :model AND v.contentHash = e.contentHash
        UNION ALL
        SELECT 'COGNITIVE' AS ownerType, c.id AS ownerId, c.content AS content, '' AS bookId,
               '' AS bookTitle, '' AS chapterTitle, c.layer AS layer, c.status AS status, v.vector AS vector
        FROM cognitive_records c
        JOIN embedding_records v ON v.ownerType = 'COGNITIVE' AND v.ownerId = c.id AND v.modelName = :model AND v.contentHash = c.contentHash
        WHERE c.deletedAt IS NULL AND c.status != 'REJECTED'
        UNION ALL
        SELECT 'PROFILE' AS ownerType, p.id AS ownerId, p.statement AS content, '' AS bookId,
               '' AS bookTitle, '' AS chapterTitle, 'PROFILE' AS layer, p.status AS status, v.vector AS vector
        FROM profile_claims p
        JOIN embedding_records v ON v.ownerType = 'PROFILE' AND v.ownerId = p.id AND v.modelName = :model AND v.contentHash = p.contentHash
        WHERE p.status != 'REJECTED'
    """)
    suspend fun getEmbeddedSearchItems(model: String): List<EmbeddedSearchItem>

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
    suspend fun upsertRecommendationCandidates(items: List<RecommendationCandidateEntity>)

    @Query("DELETE FROM recommendation_candidates")
    suspend fun clearRecommendationCandidates()

    @Transaction
    suspend fun replaceRecommendationCandidates(items: List<RecommendationCandidateEntity>) {
        clearRecommendationCandidates()
        if (items.isNotEmpty()) upsertRecommendationCandidates(items)
    }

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
