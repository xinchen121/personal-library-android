package com.xinchen.personallibrary.data

import com.xinchen.personallibrary.infrastructure.local.EvidenceChunkEntity
import com.xinchen.personallibrary.infrastructure.local.LibraryDao
import java.io.File

data class BookContextHit(
    val evidenceId: String,
    val bookId: String,
    val bookTitle: String,
    val chapterTitle: String,
    val content: String,
    val score: Float,
    val scope: String,
)

internal object BookContextRetrieval {
    private val comparisonCues = listOf("比较", "对比", "冲突", "不同", "关联", "互补", "和", "与", "compare", "different", "differ", "related", "contrast", "conflict", "versus", " vs ")

    fun select(query: String, currentBookId: String, relatedBookIds: Set<String>, candidates: List<BookContextHit>): List<BookContextHit> {
        val scoped = candidates.asSequence()
            .filter { it.bookId == currentBookId || it.bookId in relatedBookIds }
            .filter { it.content.isNotBlank() }
            .distinctBy { it.evidenceId }
            .toList()
        val current = scoped.filter { it.bookId == currentBookId }.sortedByDescending(BookContextHit::score).take(8)
        val related = scoped.filter { it.bookId in relatedBookIds }.sortedByDescending(BookContextHit::score)
        val normalizedQuery = query.lowercase()
        val asksForComparison = comparisonCues.any(normalizedQuery::contains)
        val mentionedBookIds = related.filter { normalizedQuery.contains(it.bookTitle.lowercase()) }.mapTo(hashSetOf()) { it.bookId }
        val relativeThreshold = ((related.maxOfOrNull(BookContextHit::score) ?: 0f) - .15f).coerceAtLeast(.35f)
        val selectedRelated = related.filter { hit ->
            if (mentionedBookIds.isNotEmpty()) hit.bookId in mentionedBookIds
            else hit.score >= .45f || (asksForComparison && hit.score >= relativeThreshold)
        }.ifEmpty { if (asksForComparison) related.take(1) else emptyList() }
            .groupBy(BookContextHit::bookId).values.flatMap { it.take(2) }.take(6)
        return (current + selectedRelated).take(14)
    }

    fun lexicalScore(query: String, searchableText: String): Float {
        val cleaned = query.replace(Regex("(这本书|本书|这本|请|帮我|结合|一下|哪些|什么|怎么|如何|为什么|是否|有关|关于|里面|内容|观点)"), " ")
        val terms = Regex("[\\p{L}\\p{N}]{2,}").findAll(cleaned).map { it.value }.toList()
        return terms.maxOfOrNull { HybridSearchScoring.directScore(it, searchableText) } ?: HybridSearchScoring.directScore(query, searchableText)
    }

    fun mergeSemanticAndFallback(semantic: List<BookContextHit>, fallback: List<BookContextHit>): List<BookContextHit> =
        (semantic + fallback).distinctBy(BookContextHit::evidenceId)
}

class BookContextSearchRepository(
    private val dao: LibraryDao,
    private val embeddings: LocalEmbeddingRepository,
) {
    suspend fun search(modelPath: String, tokenizerPath: String, query: String, currentBookId: String): ToolExecutionResult {
        val currentBook = dao.getBook(currentBookId)
            ?: return ToolExecutionResult("search_book_context", "当前详情页书籍已经不在本地书架中，请重新打开书籍后再试。")
        runCatching { BookRelationRepository(dao).refresh(currentBookId) }
        val relations = dao.getBookRelations(currentBookId)
        val relatedIds = relations.mapTo(linkedSetOf()) { it.targetBookId }
        val relationTypes = relations.associate { it.targetBookId to it.relationType }
        val semantic = if (File(modelPath).isFile && File(tokenizerPath).isFile) {
            runCatching { embeddings.semanticSearch(modelPath, tokenizerPath, query, 100) }.getOrDefault(emptyList())
                .filter { it.ownerType == "EVIDENCE" && (it.bookId == currentBookId || it.bookId in relatedIds) }
                .map { hit -> hit.toContextHit(currentBookId, relationTypes) }
        } else emptyList()
        val chunks = dao.getEvidenceForBook(currentBookId, 40) + relatedIds.flatMap { dao.getEvidenceForBook(it, 16) }
        val fallback = chunks.distinctBy(EvidenceChunkEntity::id).map { chunk ->
            val searchable = listOf(chunk.bookTitle, chunk.chapterTitle, chunk.content).filter(String::isNotBlank).joinToString("\n")
            chunk.toContextHit(currentBookId, relationTypes, BookContextRetrieval.lexicalScore(query, searchable))
        }
        val candidates = BookContextRetrieval.mergeSemanticAndFallback(semantic, fallback)
        val selected = BookContextRetrieval.select(query, currentBookId, relatedIds, candidates)
        if (selected.isEmpty()) {
            return ToolExecutionResult("search_book_context", "《${currentBook.title}》及其关联书籍中还没有足够的本地原文、划线或想法可以回答这个问题。")
        }
        val content = buildString {
            append("围绕《${currentBook.title}》找到 ${selected.size} 条限定范围内的证据：\n\n")
            selected.forEachIndexed { index, hit ->
                val relation = if (hit.scope == "CURRENT_BOOK") "本书" else "关联书"
                append("${index + 1}. [$relation] 位置：《${hit.bookTitle}》")
                if (hit.chapterTitle.isNotBlank()) append(" · ${hit.chapterTitle}")
                append("\n").append(hit.content).append("\n")
            }
        }.trim()
        return ToolExecutionResult(
            "search_book_context",
            content,
            evidence = selected.map { hit ->
                ToolEvidence(hit.evidenceId, hit.bookTitle, hit.chapterTitle, hit.content, hit.bookId, hit.scope)
            },
        )
    }

    private fun LayeredSemanticHit.toContextHit(currentBookId: String, relationTypes: Map<String, String>) = BookContextHit(
        ownerId, bookId, bookTitle, chapterTitle, content, score,
        if (bookId == currentBookId) "CURRENT_BOOK" else "RELATED_BOOK:${relationTypes[bookId].orEmpty()}",
    )

    private fun EvidenceChunkEntity.toContextHit(currentBookId: String, relationTypes: Map<String, String>, score: Float) = BookContextHit(
        id.toString(), bookId.orEmpty(), bookTitle, chapterTitle, content, score,
        if (bookId == currentBookId) "CURRENT_BOOK" else "RELATED_BOOK:${relationTypes[bookId].orEmpty()}",
    )
}
