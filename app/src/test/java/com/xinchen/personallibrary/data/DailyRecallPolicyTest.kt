package com.xinchen.personallibrary.data

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DailyRecallPolicyTest {
    private data class Entry(override val recallId: String, override val recallKind: String, override val recallContent: String, override val recallAtSeconds: Long, override val recallBookId: String?, override val recallBookTitle: String) : DailyRecallPolicy.Candidate

    private val today = LocalDate.of(2026, 8, 30)

    @Test
    fun freshRecordsAreNotEligibleAndEmptyPoolYieldsNull() {
        val fresh = Entry("a", DailyRecallPolicy.KIND_THOUGHT, "昨天刚写的记录", today.toEpochDay() * 86_400, null, "")
        assertNull(DailyRecallPolicy.pick(emptyList(), today))
        assertNull(DailyRecallPolicy.pick(listOf(Entry("b", DailyRecallPolicy.KIND_THOUGHT, "   ", 1L, null, "")), today))
        // 新用户语料整体还新：回退到最早一条，而不是让召回卡长期空白
        val fallback = DailyRecallPolicy.pick(listOf(fresh, Entry("c", DailyRecallPolicy.KIND_THOUGHT, "今天的另一条", today.toEpochDay() * 86_400 + 100, null, "")), today)
        assertEquals("a", fallback?.recallId)
    }

    @Test
    fun pickIsStableWithinDayAndRotatesAcrossDays() {
        val pool = (1..30).map { Entry("id-$it", DailyRecallPolicy.KIND_HIGHLIGHT, "旧划线 $it", LocalDate.of(2025, 1, it + 1).toEpochDay() * 86_400, "book-1", "旧书") }
        val todayPick = DailyRecallPolicy.pick(pool, today)
        assertEquals(todayPick, DailyRecallPolicy.pick(pool, today))
        val tomorrowPick = DailyRecallPolicy.pick(pool, today.plusDays(1))
        val picks = (0..10L).map { offset -> DailyRecallPolicy.pick(pool, today.plusDays(offset))?.recallId }.toSet()
        assertTrue(picks.size > 1)
        assertTrue(todayPick != null && tomorrowPick != null)
    }

    @Test
    fun oldRecordsCarryTheirBookContext() {
        val pool = listOf(Entry("h1", DailyRecallPolicy.KIND_HIGHLIGHT, "两年前的划线", LocalDate.of(2024, 5, 1).toEpochDay() * 86_400, "book-9", "活着"))
        val picked = DailyRecallPolicy.pick(pool, today)
        assertEquals("book-9", picked?.recallBookId)
        assertEquals("活着", picked?.recallBookTitle)
    }
}
