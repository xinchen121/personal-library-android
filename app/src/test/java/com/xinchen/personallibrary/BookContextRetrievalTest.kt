package com.xinchen.personallibrary

import com.xinchen.personallibrary.data.BookContextHit
import com.xinchen.personallibrary.data.BookContextRetrieval
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BookContextRetrievalTest {
    private val candidates = listOf(
        BookContextHit("1", "book:current", "亲密关系", "承诺", "承诺让关系得以延续。", .82f, "CURRENT_BOOK"),
        BookContextHit("2", "book:related", "自由论", "责任", "自由也意味着承担责任。", .75f, "RELATED_BOOK:SHARED_TOPIC"),
        BookContextHit("3", "book:unrelated", "饮食指南", "早餐", "早餐要注意营养。", .91f, "RELATED_BOOK:COMPLEMENTARY"),
    )

    @Test
    fun keepsCurrentAndRelevantRelatedBookButRejectsOutsideScope() {
        val selected = BookContextRetrieval.select("这本书与《自由论》有什么不同", "book:current", setOf("book:related"), candidates)
        assertEquals(listOf("book:current", "book:related"), selected.map { it.bookId })
        assertFalse(selected.any { it.bookId == "book:unrelated" })
        assertTrue(selected.all { it.chapterTitle.isNotBlank() })
    }

    @Test
    fun ordinaryCurrentBookQuestionDoesNotPullWeakRelatedEvidence() {
        val weakRelated = candidates[1].copy(score = .10f)
        val selected = BookContextRetrieval.select("本书怎样解释承诺", "book:current", setOf("book:related"), listOf(candidates[0], weakRelated))
        assertEquals(listOf("book:current"), selected.map { it.bookId })
    }

    @Test
    fun englishComparisonCueIncludesTheRelevantRelatedBook() {
        val selected = BookContextRetrieval.select("How this book differs from the related book", "book:current", setOf("book:related"), listOf(candidates[0], candidates[1].copy(score = 0f)))
        assertEquals(listOf("book:current", "book:related"), selected.map { it.bookId })
    }

    @Test
    fun lexicalFallbackBackfillsRelatedBookMissingFromEmbeddings() {
        val semanticCurrentOnly = listOf(candidates[0])
        val merged = BookContextRetrieval.mergeSemanticAndFallback(semanticCurrentOnly, listOf(candidates[0].copy(score = 0f), candidates[1]))
        assertEquals(listOf("1", "2"), merged.map { it.evidenceId })
    }
}
