package com.xinchen.personallibrary

import com.xinchen.personallibrary.data.RecommendationInput
import com.xinchen.personallibrary.data.RecommendationScorer
import com.xinchen.personallibrary.infrastructure.local.BookEntity
import com.xinchen.personallibrary.infrastructure.local.EvidenceChunkEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RecommendationScorerTest {
    private val now = 1_800_000_000_000L
    private fun input(id: String, title: String, progress: Float, content: String, action: String? = null) = RecommendationInput(
        BookEntity(id, "weread", title, readingProgress = progress, highlightCount = 3, updatedAt = now - 86_400_000),
        listOf(EvidenceChunkEntity(id.hashCode().toLong(), "highlight", id, id, title, "章节", content, content, id, "v1", now)),
        action?.let(::setOf).orEmpty(),
    )

    @Test fun ranksRelevantUnfinishedBookFirstDeterministically() {
        val relevant = input("1", "亲密关系", .4f, "关系需要理解边界与责任")
        val unrelated = input("2", "数学史", .4f, "数字与证明")
        val first = RecommendationScorer.rank(listOf(unrelated, relevant), listOf("关系", "边界"), now)
        val second = RecommendationScorer.rank(listOf(unrelated, relevant), listOf("关系", "边界"), now)
        assertEquals("1", first.first().input.book.id)
        assertEquals(first.map { it.input.book.id }, second.map { it.input.book.id })
        assertTrue(first.size <= 3)
    }

    @Test fun excludesExplicitlyRejectedBook() {
        val rejected = input("1", "亲密关系", .4f, "关系与边界", "NOT_INTERESTED")
        assertTrue(RecommendationScorer.rank(listOf(rejected), listOf("关系"), now).isEmpty())
    }

    @Test fun unreadBookRanksBeforeMoreRelevantStartedBook() {
        val unread = RecommendationInput(
            BookEntity("unread", "weread", "新书", readingState = "UNREAD", updatedAt = now),
            emptyList(),
        )
        val started = input("started", "亲密关系", .4f, "关系 边界 责任")
        val ranked = RecommendationScorer.rank(listOf(started, unread), listOf("关系", "边界", "责任"), now)
        assertEquals(listOf("unread", "started"), ranked.map { it.input.book.id })
        assertEquals("EXPLORE", ranked.first().fitType)
    }

    @Test fun finishedBookNeverEntersRecommendations() {
        val finished = RecommendationInput(
            BookEntity("finished", "weread", "读完的书", readingProgress = 1f, readingState = "FINISHED", updatedAt = now),
            emptyList(),
        )
        assertTrue(RecommendationScorer.rank(listOf(finished), emptyList(), now).isEmpty())
    }
}
