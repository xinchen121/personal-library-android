package com.xinchen.personallibrary

import com.xinchen.personallibrary.data.BookRelationEngine
import com.xinchen.personallibrary.data.BookRelationInput
import com.xinchen.personallibrary.infrastructure.local.BookEntity
import com.xinchen.personallibrary.infrastructure.local.EvidenceChunkEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BookRelationEngineTest {
    private fun input(id: String, title: String, text: String) = BookRelationInput(
        BookEntity(id, "test", title, "作者"),
        listOf(EvidenceChunkEntity(id = id.hashCode().toLong(), sourceType = "highlight", sourceId = id, bookId = id, bookTitle = title, chapterTitle = "测试章节", content = text, normalizedContent = text, contentHash = id, chunkVersion = "test", createdAt = 1)),
    )

    @Test fun sharedTopicRanksFirstAndDoesNotInventConflict() {
        val source = input("1", "亲密关系", "关系需要边界与责任")
        val shared = input("2", "关系心理学", "亲密关系中的边界")
        val other = input("3", "AI 工具", "Agent 使用工具完成行动")
        val result = BookRelationEngine.relate(source, listOf(source, other, shared))
        assertEquals("2", result.first().target.book.id)
        assertEquals("SHARED_TOPIC", result.first().relationType)
        assertTrue(result.first().commonPoints.contains("本书："))
        assertTrue(result.first().conflictingPoints.contains("证据尚不足"))
        assertFalse(result.any { it.target.book.id == source.book.id })
        assertFalse(result.any { it.target.book.id == other.book.id })
    }
}
