package com.xinchen.personallibrary.data

import com.xinchen.personallibrary.infrastructure.local.EvidenceChunkEntity
import java.time.LocalDateTime
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TimelineEvidencePolicyTest {
    private val zoneId = ZoneId.of("Asia/Shanghai")

    @Test
    fun selectionExcludesAiContentAndKeepsEveryRepresentedMonth() {
        val items = buildList {
            add(evidence(1, "assistant_message", "2026-01-02T10:00:00", "AI生成的解释"))
            repeat(8) { index -> add(evidence(10L + index, "conversation_message", "2026-01-${10 + index}T10:00:00", "一月对话$index")) }
            add(evidence(30, "reflection", "2026-02-10T10:00:00", "二月读书想法"))
            add(evidence(40, "thought", "2026-03-10T10:00:00", "三月随想", chapter = "坚定"))
            add(evidence(50, "highlight", "2026-04-10T10:00:00", "四月划线"))
        }

        val selected = TimelineEvidencePolicy.select(items, limit = 4, zoneId = zoneId)

        assertEquals(4, selected.size)
        assertFalse(selected.any { it.sourceType == "assistant_message" })
        assertEquals(
            setOf("2026-01", "2026-02", "2026-03", "2026-04"),
            selected.map { TimelineEvidencePolicy.describe(it, zoneId).yearMonth }.toSet(),
        )
    }

    @Test
    fun descriptorUsesLocalMonthAndSeparatesThoughtMood() {
        val thought = evidence(1, "thought", "2026-02-01T00:30:00", "我决定慢下来", book = "日常记录", chapter = "平静")

        val descriptor = TimelineEvidencePolicy.describe(thought, zoneId)

        assertEquals("2026-02-01", descriptor.date)
        assertEquals("2026-02", descriptor.yearMonth)
        assertEquals("USER", descriptor.authorType)
        assertEquals("USER_EXPRESSION", descriptor.semanticType)
        assertEquals("平静", descriptor.mood)
        assertTrue(descriptor.bookTitle.isBlank())
        assertTrue(descriptor.chapterTitle.isBlank())
    }

    @Test
    fun highlightIsReadingContextInsteadOfUserOpinion() {
        val descriptor = TimelineEvidencePolicy.describe(
            evidence(1, "highlight", "2026-02-01T10:00:00", "书中原文", book = "边界", chapter = "第一章"),
            zoneId,
        )

        assertEquals("IMPORTED", descriptor.authorType)
        assertEquals("READING_HIGHLIGHT", descriptor.semanticType)
        assertEquals("边界", descriptor.bookTitle)
    }

    private fun evidence(
        id: Long,
        sourceType: String,
        localDateTime: String,
        content: String,
        book: String = "",
        chapter: String = "",
    ) = EvidenceChunkEntity(
        id = id,
        sourceType = sourceType,
        sourceId = "$sourceType:$id",
        bookId = null,
        bookTitle = book,
        chapterTitle = chapter,
        content = content,
        normalizedContent = content,
        contentHash = "hash:$id",
        chunkVersion = "test",
        createdAt = LocalDateTime.parse(localDateTime).atZone(zoneId).toEpochSecond(),
    )
}
