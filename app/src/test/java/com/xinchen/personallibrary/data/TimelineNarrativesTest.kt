package com.xinchen.personallibrary.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TimelineNarrativesTest {
    @Test
    fun periodNarrativeHidesInternalLayerLabels() {
        val period = period(userNarrative = "INFERENCE：你开始更重视自己的边界。")

        val result = TimelineNarratives.periodNarrative(period)

        assertEquals("你开始更重视自己的边界。", result)
        assertFalse(result.contains("INFERENCE"))
    }

    @Test
    fun topicStoryDescribesChangeAcrossMonths() {
        val first = period(id = "1", start = "2026-01-01", end = "2026-02-01", title = "向外寻找", state = "寻找他人的答案")
        val last = period(id = "2", start = "2026-03-01", end = "2026-04-01", title = "建立边界", state = "形成自己的判断", change = "你不再只寻找标准答案，开始明确自己的边界。")

        val story = TimelineNarratives.topicStory(setOf("关系"), listOf(first, last))!!

        assertEquals("2026-01-01 — 2026-04-01", story.dateRange)
        assertTrue(story.title.contains("向外寻找"))
        assertEquals("你不再只寻找标准答案，开始明确自己的边界。", story.overview)
    }

    @Test
    fun inferenceReasonUsesCautiousUserFacingNote() {
        val finding = TimelineFinding("1", "关系", "INFERENCE", "可能更重视边界", "PENDING", .6f, emptyList())

        assertTrue(TimelineNarratives.reasonNote(finding).contains("不是对你的定论"))
    }

    @Test
    fun darkLineCatalogKeepsExactlyFiveIndependentRooms() {
        assertEquals(
            listOf("SELF_DIRECTION", "EMOTION_REGULATION", "VALUE_ORDER", "RELATION_BOUNDARY", "ACTION_CREATION"),
            TimelineDarkLineCatalog.all.map(TimelineDarkLine::id),
        )
        assertEquals(5, TimelineDarkLineCatalog.ids.size)
        assertFalse(TimelineDarkLineCatalog.all.any { it.title in setOf("阅读", "工作") })
    }

    private fun period(
        id: String = "period",
        start: String = "2026-01-01",
        end: String = "2026-02-01",
        title: String = "整理",
        state: String = "重新理解关系",
        userNarrative: String = "",
        change: String = "",
    ) = TimelinePeriod(id, start, end, title, state, "你在整理自己的判断。", .8f, setOf("关系"), emptyList(), userNarrative, change)
}
