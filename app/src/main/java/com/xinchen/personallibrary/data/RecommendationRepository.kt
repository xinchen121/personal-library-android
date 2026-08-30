package com.xinchen.personallibrary.data

import com.xinchen.personallibrary.infrastructure.local.BookEntity
import com.xinchen.personallibrary.infrastructure.local.BookRecommendationEntity
import com.xinchen.personallibrary.infrastructure.local.EvidenceChunkEntity
import com.xinchen.personallibrary.infrastructure.local.LibraryDao
import com.xinchen.personallibrary.infrastructure.local.RecommendationBatchEntity
import com.xinchen.personallibrary.infrastructure.local.RecommendationCandidateEntity
import com.xinchen.personallibrary.infrastructure.local.RecommendationEvidenceEntity
import com.xinchen.personallibrary.infrastructure.local.RecommendationFeedbackEntity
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
    val discoveryReason: String = "",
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
    const val VERSION = "local-recommendation-v2"

    fun rank(inputs: List<RecommendationInput>, contextTopics: List<String>, now: Long, limit: Int = 3): List<ScoredRecommendation> = inputs
        .asSequence()
        .filterNot { "NOT_INTERESTED" in it.feedbackActions }
        .filterNot { effectiveReadingState(it.book) == "FINISHED" }
        .map { input -> score(input, contextTopics.distinct(), now) }
        .filter { it.score > .12f }
        .sortedWith(
            compareBy<ScoredRecommendation> { if (effectiveReadingState(it.input.book) == "UNREAD") 0 else 1 }
                .thenByDescending { it.score }
                .thenByDescending { it.input.book.updatedAt }
                .thenBy { it.input.book.title },
        )
        .distinctBy { it.input.book.id }
        .take(limit.coerceIn(1, 3))
        .toList()

    private fun score(input: RecommendationInput, contextTopics: List<String>, now: Long): ScoredRecommendation {
        val book = input.book
        val searchable = buildString {
            append(book.title).append(' ').append(book.author).append(' ').append(book.intro).append(' ').append(book.category)
            input.evidence.take(30).forEach { append(' ').append(it.chapterTitle).append(' ').append(it.content) }
        }
        val matched = contextTopics.filter { it.length >= 2 && searchable.contains(it, ignoreCase = true) }.take(3)
        val topicScore = if (contextTopics.isEmpty()) 0f else matched.size.toFloat() / min(3, contextTopics.size).coerceAtLeast(1)
        val readingState = effectiveReadingState(book)
        val continuity = when (readingState) {
            "STARTED" -> .25f
            "UNREAD" -> .14f
            else -> -.12f
        }
        val noteSignal = min(.15f, (book.highlightCount + book.reflectionCount) * .015f)
        val ageDays = ((now - book.updatedAt).coerceAtLeast(0) / 86_400_000f)
        val recency = (.15f * (1f - ageDays / 90f)).coerceIn(0f, .15f)
        val feedbackPenalty = if ("DISMISS" in input.feedbackActions) .25f else 0f
        val score = (.35f * topicScore + continuity + noteSignal + recency - feedbackPenalty).coerceIn(0f, 1f)
        val fitType = when {
            readingState == "STARTED" -> "CONTINUE"
            readingState == "UNREAD" -> "EXPLORE"
            matched.isNotEmpty() -> "REFLECT"
            else -> "EXPLORE"
        }
        val reason = when {
            matched.isNotEmpty() && fitType == "CONTINUE" -> "你最近持续关注“${matched.joinToString("、")}”，而这本书仍在阅读中，适合此刻继续。"
            matched.isNotEmpty() -> "你最近持续关注“${matched.joinToString("、")}”，而这本书尚未读过，可以从新的角度继续这条思考线索。"
            fitType == "CONTINUE" -> "这本书还没有读完，并且已经留下 ${book.highlightCount + book.reflectionCount} 条阅读痕迹，适合延续。"
            input.discoveryReason.isNotBlank() -> "这本书尚未读过；微信读书的候选理由是“${input.discoveryReason.take(80)}”，可以作为当前的探索选项。"
            else -> "这本书尚未充分展开，可以作为当前书架中的探索选项。"
        }
        val caveat = if (input.evidence.isEmpty()) "本地还没有这本书的笔记，当前依据来自书籍信息与你的时间轴主题。" else ""
        return ScoredRecommendation(input, score, fitType, reason, matched, caveat)
    }

}

class RecommendationRepository(private val dao: LibraryDao) {
    val homeRecommendations: Flow<List<RecommendationCard>> = combine(
        dao.observeRecommendations("HOME"),
        dao.observeBooks(),
        dao.observeRecommendationCandidates(),
        dao.observeTimelinePeriods(),
        dao.observeProfileClaims(),
    ) { recommendations, books, candidates, periods, profiles ->
        if (!PersonalizationReadiness.isReady(periods.isNotEmpty(), profiles.any { it.id == ProfileRepository.NARRATIVE_ID && it.status != "REJECTED" })) {
            return@combine emptyList()
        }
        val byId = (books + candidates.map(RecommendationCandidateEntity::toBook)).associateBy(BookEntity::id)
        recommendations.distinctBy(BookRecommendationEntity::id).take(3).mapNotNull { item -> byId[item.bookId]?.let { book -> item.toCard(book) } }
    }

    /** Reads exactly the currently active home batch without generating or replacing recommendations. */
    suspend fun currentHome(now: Long = System.currentTimeMillis()): List<RecommendationCard> {
        val batch = dao.getActiveRecommendationBatch("HOME", now) ?: return emptyList()
        val books = (dao.getAllBooks() + dao.getRecommendationCandidates().map(RecommendationCandidateEntity::toBook)).associateBy(BookEntity::id)
        return dao.getRecommendationsForBatch(batch.id).mapNotNull { item -> books[item.bookId]?.let { item.toCard(it) } }.take(3)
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
            val books = (dao.getAllBooks() + dao.getRecommendationCandidates().map(RecommendationCandidateEntity::toBook)).associateBy(BookEntity::id)
            return dao.getRecommendationsForBatch(existing.id).mapNotNull { item -> books[item.bookId]?.let { item.toCard(it) } }
        }
        val books = dao.getAllBooks()
        val candidates = dao.getRecommendationCandidates()
        val feedback = dao.getAllRecommendationFeedback().groupBy { it.bookId }.mapValues { (_, items) -> items.mapTo(hashSetOf()) { it.action } }
        val inputs = buildInputs(books, candidates, feedback)
        if (inputs.isEmpty()) return emptyList()
        val knownTopics = listOf("自我成长", "情绪", "关系", "工作", "阅读", "价值观", "自由", "责任", "边界", "亲密", "学习", "行动")
        val contextText = buildString {
            profiles.take(30).forEach { append(it.statement).append(' ') }
            append(readyTimeline.topics).append(' ').append(readyTimeline.summary)
        }
        val topics = (readyTimeline.topics.split('|', ',', '、') + knownTopics.filter(contextText::contains)).map(String::trim).filter { it.length >= 2 }.distinct()
        val ranked = RecommendationScorer.rank(inputs, topics, now)
        val contextHash = hash(contextText + inputs.joinToString { "${it.book.id}:${it.book.updatedAt}" })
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

    private suspend fun buildInputs(
        books: List<BookEntity>,
        candidates: List<RecommendationCandidateEntity>,
        feedback: Map<String, Set<String>>,
    ): List<RecommendationInput> {
        val candidateInputs = candidates.map { candidate ->
            RecommendationInput(candidate.toBook(), emptyList(), feedback[candidate.id].orEmpty(), candidate.discoveryReason)
        }
        val candidateIds = candidateInputs.mapTo(hashSetOf()) { it.book.id }
        val unreadInputs = books
            .filter { it.source != "weread_album" && effectiveReadingState(it) == "UNREAD" && it.id !in candidateIds }
            .map { book -> RecommendationInput(book, dao.getEvidenceForBook(book.id), feedback[book.id].orEmpty()) }
        val primaryPool = unreadInputs + candidateInputs
        if (primaryPool.isNotEmpty()) return primaryPool
        return books
            .filter { it.source != "weread_album" && effectiveReadingState(it) == "STARTED" }
            .map { book -> RecommendationInput(book, dao.getEvidenceForBook(book.id), feedback[book.id].orEmpty()) }
    }
}

internal fun RecommendationCandidateEntity.toBook() = BookEntity(
    id = id,
    source = "weread_candidate",
    title = title,
    author = author,
    coverUrl = coverUrl,
    intro = intro,
    category = category,
    deepLink = deepLink,
    readingState = "UNREAD",
    updatedAt = updatedAt,
)

private fun effectiveReadingState(book: BookEntity): String = when {
    book.readingState == "FINISHED" || book.readingProgress >= .95f -> "FINISHED"
    book.readingState == "STARTED" || book.readingProgress > 0f || book.highlightCount > 0 || book.reflectionCount > 0 -> "STARTED"
    else -> "UNREAD"
}
