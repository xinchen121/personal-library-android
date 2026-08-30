package com.xinchen.personallibrary.data

import com.xinchen.personallibrary.infrastructure.local.TopicFindingRow
import com.xinchen.personallibrary.infrastructure.local.ViewpointChangeEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ViewpointEvolutionPolicyTest {
    private fun row(findingId: String, topic: String, content: String, yearMonth: String, startAt: Long) =
        TopicFindingRow(findingId, topic, "OPINION", content, "CONFIRMED", yearMonth, startAt, "原始书摘")

    @Test
    fun identicalExpressionsScoreFullSimilarityAndProduceNoCandidate() {
        val text = "稳定是自由的前提，先有稳定才敢谈选择"
        assertTrue(ViewpointEvolutionPolicy.similarity(text, text) >= 0.99f)
        val rows = listOf(row("f1", "稳定与自由", text, "2025-05", 10), row("f2", "稳定与自由", text, "2025-07", 20))
        assertTrue(ViewpointEvolutionPolicy.candidates(rows, emptyList()).isEmpty())
    }

    @Test
    fun sameTopicWithDifferentEarlyAndRecentViewsYieldsOneCandidate() {
        val rows = listOf(
            row("f1", "稳定与自由", "稳定让我更安心，我不愿意冒险", "2025-05", 10),
            row("f-mid", "稳定与自由", "稳定让我更安心，我不愿意冒险", "2025-06", 15),
            row("f2", "稳定与自由", "自由是选择自己愿意承担的责任", "2025-08", 30),
            row("f3", "其他主题", "完全无关的另一条记录", "2025-08", 31),
        )
        val candidates = ViewpointEvolutionPolicy.candidates(rows, emptyList())
        assertEquals(1, candidates.size)
        val candidate = candidates.single()
        assertEquals("稳定与自由", candidate.topic)
        assertEquals("f1", candidate.old.findingId)
        assertEquals("f2", candidate.new.findingId)
        assertTrue(candidate.similarity < 0.72f)
    }

    @Test
    fun decidedPairsNeverReappearAndSingleFindingTopicsAreSkipped() {
        val rows = listOf(
            row("f1", "稳定与自由", "稳定让我更安心，我不愿意冒险", "2025-05", 10),
            row("f2", "稳定与自由", "自由是选择自己愿意承担的责任", "2025-08", 30),
            row("solo", "孤独主题", "只有一个时期的表达不该成对", "2025-08", 40),
        )
        val decided = listOf(ViewpointChangeEntity("vp:x:y:z:DISMISSED", "稳定与自由", "f1", "f2", "2025-05", "2025-08", "DISMISSED"))
        assertTrue(ViewpointEvolutionPolicy.candidates(rows, decided).isEmpty())
    }
}
