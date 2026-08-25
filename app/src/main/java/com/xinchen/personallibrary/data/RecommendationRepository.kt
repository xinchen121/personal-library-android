package com.xinchen.personallibrary.data

import com.xinchen.personallibrary.data.local.BookEntity
import com.xinchen.personallibrary.data.local.BookRecommendationEntity
import com.xinchen.personallibrary.data.local.EvidenceChunkEntity
import com.xinchen.personallibrary.data.local.LibraryDao
import com.xinchen.personallibrary.data.local.RecommendationBatchEntity
import com.xinchen.personallibrary.data.local.RecommendationEvidenceEntity
import com.xinchen.personallibrary.data.local.RecommendationFeedbackEntity
import java.security.MessageDigest
import java.util.UUID
import kotlin.math.min
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine

data class RecommendationCard(
    val id: String,
    val book: BookEntity,
    val fitType: String,
    val score: Float,
    val reasonNow: String,
    val matchedTopics: List<String>,
    val caveat: String,
)

data class RecommendationInput(
    val book: BookEntity,
    val evidence: List<EvidenceChunkEntity>,
    val feedbackActions: Set<String> = emptySet(),
)

data class ScoredRecommendation(
    val input: RecommendationInput,
    val score: Float,
    val fitType: String,
    val reason: String,
    val topics: List<String>,
    val caveat: String,
)

object RecommendationScorer {
    const val VERSION = "local-recommendation-v1"

    fun rank(inputs: List<RecommendationInput>, contextTopics: List<String>, now: Long, limit: Int = 3): List<ScoredRecommendation> = inputs
        .asSequence()
        .filterNot { "NOT_INTERESTED" in it.feedbackActions }
        .map { input -> score(input, contextTopics.distinct(), now) }
        .filter { it.score > .12f }
        .sortedWith(compareByDescending<ScoredRecommendation> { it.score }.thenByDescending { it.input.book.updatedAt }.thenBy { it.input.book.title })
        .distinctBy { it.input.book.id }
        .take(limit.coerceIn(1, 3))
        .toList()

    private fun score(input: RecommendationInput, contextTopics: List<String>, now: Long): ScoredRecommendation {
        val book = input.book
        val searchable = buildString {
            append(book.title).append(' ').append(book.author)
            input.evidence.take(30).forEach { append(' ').append(it.chapterTitle).append(' ').append(it.content) }
        }
        val matched = contextTopics.filter { it.length >= 2 && searchable.contains(it, ignoreCase = true) }.take(3)
        val topicScore = if (contextTopics.isEmpty()) 0f else matched.size.toFloat() / min(3, contextTopics.size).coerceAtLeast(1)
        val continuity = when {
            book.readingProgress in .05f..<.95f -> .25f
            book.readingProgress < .05f -> .10f
            else -> -.12f
        }
        val noteSignal = min(.15f, (book.highlightCount + book.reflectionCount) * .015f)
        val ageDays = ((now - book.updatedAt).coerceAtLeast(0) / 86_400_000f)
        val recency = (.15f * (1f - ageDays / 90f)).coerceIn(0f, .15f)
        val feedbackPenalty = if ("DISMISS" in input.feedbackActions) .25f else 0f
        val score = (.35f * topicScore + continuity + noteSignal + recency - feedbackPenalty).coerceIn(0f, 1f)
        val fitType = when {
            book.readingProgress in .05f..<.95f -> "CONTINUE"
            matched.isNotEmpty() -> "REFLECT"
            else -> "EXPLORE"
        }
        val reason = when {
            matched.isNotEmpty() && fitType == "CONTINUE" -> "你最近持续关注“${matched.joinToString("、")}”，而这本书仍在阅读中，适合此刻继续。"
            matched.isNotEmpty() -> "这本书与你最近关注的“${matched.joinToString("、")}”直接相关，适合现在重新打开。"
            fitType == "CONTINUE" -> "这本书还没有读完，并且已经留下 ${book.highlightCount + book.reflectionCount} 条阅读痕迹，适合延续。"
            else -> "这本书尚未充分展开，可以作为当前书架中的探索选项。"
        }
        val caveat = if (input.evidence.isEmpty()) "本地还没有足够笔记，推荐依据主要来自阅读进度。" else ""
        return ScoredRecommendation(input, score, fitType, reason, matched, caveat)
    }
}

class RecommendationRepository(private val dao: LibraryDao) {
    val homeRecommendations: Flow<List<RecommendationCard>> = combine(
        dao.observeRecommendations("HOME"),
        dao.observeBooks(),
        dao.observeTimelinePeriods(),
        dao.observeProfileClaims(),
    ) { recommendations, books, periods, profiles ->
        if (!PersonalizationReadiness.isReady(periods.isNotEmpty(), profiles.any { it.id == ProfileRepository.NARRATIVE_ID && it.status != "REJECTED" })) {
            return@combine emptyList()
        }
        val byId = books.associateBy(BookEntity::id)
        recommendations.distinctBy(BookRecommendationEntity::id).take(3).mapNotNull { item -> byId[item.bookId]?.let { book -> item.toCard(book) } }
    }

    suspend fun refreshHome(force: Boolean = false, now: Long = System.currentTimeMillis()): List<RecommendationCard> {
        val timeline = dao.getRecentTimelinePeriods(1).firstOrNull()
        val narrative = dao.getProfileClaim(ProfileRepository.NARRATIVE_ID)?.takeIf { it.status != "REJECTED" }
        if (!PersonalizationReadiness.isReady(timeline != null, narrative != null)) {
            dao.clearRecommendations("HOME")
            return emptyList()
        }
        val readyTimeline = requireNotNull(timeline)
        val readyNarrative = requireNotNull(narrative)
        val profiles = dao.getActiveProfileClaims().filter { it.layer != "NARRATIVE" }
        val profileVersion = hash(readyNarrative.contentHash + profiles.joinToString { it.contentHash })
        val existing = dao.getActiveRecommendationBatch("HOME", now)
        if (!force && existing != null && existing.timelinePeriodId == readyTimeline.id && existing.profileVersion == profileVersion) {
            val books = dao.getAllBooks().associateBy(BookEntity::id)
            return dao.getRecommendationsForBatch(existing.id).mapNotNull { item -> books[item.bookId]?.let { item.toCard(it) } }
        }
        val books = dao.getAllBooks()
        if (books.isEmpty()) return emptyList()
        val knownTopics = listOf("自我成长", "情绪", "关系", "工作", "阅读", "价值观", "自由", "责任", "边界", "亲密", "学习", "行动")
        val contextText = buildString {
            profiles.take(30).forEach { append(it.statement).append(' ') }
            append(readyTimeline.topics).append(' ').append(readyTimeline.summary)
        }
        val topics = (readyTimeline.topics.split('|', ',', '、') + knownTopics.filter(contextText::contains)).map(String::trim).filter { it.length >= 2 }.distinct()
        val feedback = dao.getAllRecommendationFeedback().groupBy { it.bookId }.mapValues { (_, items) -> items.mapTo(hashSetOf()) { it.action } }
        val inputs = books.map { book -> RecommendationInput(book, dao.getEvidenceForBook(book.id), feedback[book.id].orEmpty()) }
        val ranked = RecommendationScorer.rank(inputs, topics, now)
        val contextHash = hash(contextText + books.joinToString { "${it.id}:${it.updatedAt}" })
        val batch = RecommendationBatchEntity(UUID.randomUUID().toString(), "HOME", contextHash, profileVersion, readyTimeline.id, RecommendationScorer.VERSION, expiresAt = now + 86_400_000L)
        val records = ranked.mapIndexed { index, item ->
            BookRecommendationEntity(
                id = UUID.randomUUID().toString(), batchId = batch.id, bookId = item.input.book.id, surface = "HOME",
                fitType = item.fitType, score = item.score, reasonNow = item.reason,
                matchedTopics = item.topics.joinToString("|"), caveat = item.caveat, ordinal = index,
            )
        }
        val evidence = records.zip(ranked).flatMap { (record, item) ->
            val selected = item.input.evidence.sortedByDescending { evidence -> evidence.createdAt }.let { values ->
                if (item.topics.isEmpty()) values.take(1) else values.filter { evidence -> item.topics.any(evidence.content::contains) }.ifEmpty { values }.take(3)
            }
            selected.mapIndexed { index, source -> RecommendationEvidenceEntity("RECOMMENDATION", record.id, "EVIDENCE", source.id.toString(), "支持当前推荐主题或阅读连续性", index) }
        }
        dao.replaceRecommendations(batch, records, evidence)
        return records.zip(ranked).map { (record, item) -> record.toCard(item.input.book) }
    }

    suspend fun recordFeedback(recommendationId: String?, bookId: String, action: String, detail: String = ""): List<RecommendationCard> {
        require(action in setOf("DISMISS", "NOT_INTERESTED", "OPEN", "HELPFUL")) { "不支持的推荐反馈" }
        dao.insertRecommendationFeedback(RecommendationFeedbackEntity(UUID.randomUUID().toString(), recommendationId, bookId, action, detail.take(300)))
        if (action in setOf("DISMISS", "NOT_INTERESTED") && recommendationId != null) dao.updateRecommendationStatus(recommendationId, action)
        return refreshHome(force = true)
    }

    private fun BookRecommendationEntity.toCard(book: BookEntity) = RecommendationCard(id, book, fitType, score, reasonNow, matchedTopics.split('|').filter(String::isNotBlank), caveat)
    private fun hash(value: String): String = MessageDigest.getInstance("SHA-256").digest(value.toByteArray()).joinToString("") { "%02x".format(it) }
}
