package com.xinchen.personallibrary.data

import com.xinchen.personallibrary.data.local.BookEntity
import com.xinchen.personallibrary.data.local.BookRelationEntity
import com.xinchen.personallibrary.data.local.EvidenceChunkEntity
import com.xinchen.personallibrary.data.local.LibraryDao
import com.xinchen.personallibrary.data.local.RecommendationEvidenceEntity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine

data class BookRelationCard(val book: BookEntity, val relationType: String, val summary: String, val commonPoints: String, val conflictingPoints: String, val confidence: Float)
data class BookRelationInput(val book: BookEntity, val evidence: List<EvidenceChunkEntity>)
data class ScoredBookRelation(val target: BookRelationInput, val relationType: String, val summary: String, val commonPoints: String, val conflictingPoints: String, val confidence: Float, val evidence: List<EvidenceChunkEntity>)

object BookRelationEngine {
    const val VERSION = "local-book-relation-v1"
    private val topics = listOf("关系", "亲密", "边界", "自由", "责任", "成长", "情绪", "工作", "学习", "行动", "认知", "工具", "Agent", "价值观")

    fun relate(source: BookRelationInput, candidates: List<BookRelationInput>, limit: Int = 3): List<ScoredBookRelation> {
        val sourceTopics = topics.filter { source.searchableText().contains(it, ignoreCase = true) }
        return candidates.asSequence().filter { it.book.id != source.book.id }.map { target ->
            val targetText = target.searchableText()
            val shared = sourceTopics.filter { targetText.contains(it, ignoreCase = true) }.distinct().take(3)
            val type = if (shared.isNotEmpty()) "SHARED_TOPIC" else "COMPLEMENTARY"
            val selectedEvidence = (source.evidence.take(1) + target.evidence.take(1)).distinctBy(EvidenceChunkEntity::id)
            val confidence = (.36f + shared.size * .16f + selectedEvidence.size * .07f).coerceAtMost(.92f)
            val summary = if (shared.isNotEmpty()) "《${target.book.title}》与本书共同讨论“${shared.joinToString("、")}”，适合对照阅读。" else "《${target.book.title}》提供了不同的观察角度，可作为本书的补充阅读。"
            val common = when {
                selectedEvidence.size >= 2 -> "本书：${selectedEvidence[0].content.take(72)}\n关联书：${selectedEvidence[1].content.take(72)}"
                shared.isNotEmpty() -> "共同主题：${shared.joinToString("、")}"
                else -> "两本书都已进入你的本地图书馆。"
            }
            ScoredBookRelation(target, type, summary, common, "本地证据尚不足以确认两本书存在观点冲突。", confidence, selectedEvidence)
        }.sortedWith(compareByDescending<ScoredBookRelation> { it.confidence }.thenByDescending { it.target.book.updatedAt }.thenBy { it.target.book.title })
            .take(limit.coerceIn(1, 3)).toList()
    }

    private fun BookRelationInput.searchableText() = buildString {
        append(book.title).append(' ').append(book.author)
        evidence.take(30).forEach { append(' ').append(it.chapterTitle).append(' ').append(it.content) }
    }
}

class BookRelationRepository(private val dao: LibraryDao) {
    fun observe(bookId: String): Flow<List<BookRelationCard>> = combine(dao.observeBookRelations(bookId), dao.observeBooks()) { relations, books ->
        val byId = books.associateBy(BookEntity::id)
        relations.mapNotNull { relation -> byId[relation.targetBookId]?.let { relation.toCard(it) } }
    }

    suspend fun refresh(bookId: String, now: Long = System.currentTimeMillis()): List<BookRelationCard> {
        val inputs = dao.getAllBooks().map { BookRelationInput(it, dao.getEvidenceForBook(it.id)) }
        val source = inputs.firstOrNull { it.book.id == bookId } ?: return emptyList()
        val scored = BookRelationEngine.relate(source, inputs)
        val relations = scored.map { item -> BookRelationEntity(source.book.id, item.target.book.id, item.relationType, item.summary, item.commonPoints, item.conflictingPoints, item.confidence, BookRelationEngine.VERSION, now) }
        val evidence = scored.flatMap { item ->
            val targetId = "$bookId|${item.target.book.id}|${item.relationType}"
            item.evidence.mapIndexed { index, chunk -> RecommendationEvidenceEntity("BOOK_RELATION", targetId, "EVIDENCE", chunk.id.toString(), "支持书籍关联判断", index) }
        }
        dao.replaceBookRelations(bookId, relations, evidence)
        return relations.mapIndexed { index, relation -> relation.toCard(scored[index].target.book) }
    }

    private fun BookRelationEntity.toCard(book: BookEntity) = BookRelationCard(book, relationType, summary, commonPoints, conflictingPoints, confidence)
}
