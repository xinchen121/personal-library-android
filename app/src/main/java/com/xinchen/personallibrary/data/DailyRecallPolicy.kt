package com.xinchen.personallibrary.data

import java.time.LocalDate

/**
 * “过去的你”每日召回卡：从用户自己的旧记录里挑一条重新呈现。
 * 选择是确定性的——同一天多次打开看到同一条，第二天换一条，不需要网络和模型。
 */
object DailyRecallPolicy {
    const val KIND_HIGHLIGHT = "HIGHLIGHT"
    const val KIND_REFLECTION = "REFLECTION"
    const val KIND_THOUGHT = "THOUGHT"

    data class RecallItem(
        val id: String,
        val kind: String,
        val content: String,
        val occurredAtSeconds: Long,
        val bookId: String?,
        val bookTitle: String,
    )

    interface Candidate {
        val recallId: String
        val recallKind: String
        val recallContent: String
        val recallAtSeconds: Long
        val recallBookId: String?
        val recallBookTitle: String
    }

    fun <T : Candidate> pick(pool: List<T>, today: LocalDate, minAgeDays: Long = 14): T? {
        val eligible = pool.filter { it.recallContent.isNotBlank() && it.recallAtSeconds > 0 }
        if (eligible.isEmpty()) return null
        // 优先“足够老”的记录；语料整体都还新时（新用户头两周），回退到最早的一条，
        // 保证召回卡不因为门槛而长期空白。
        return eligible.filter { isOldEnough(it.recallAtSeconds, today, minAgeDays) }
            .takeIf { it.isNotEmpty() }
            ?.maxBy { stableScore(it.recallId, today) }
            ?: eligible.minBy { it.recallAtSeconds }
    }

    fun isOldEnough(occurredAtSeconds: Long, today: LocalDate, minAgeDays: Long): Boolean {
        val occurred = LocalDate.ofEpochDay(occurredAtSeconds / 86_400)
        return !occurred.isAfter(today.minusDays(minAgeDays))
    }

    /** 按天稳定、跨天轮换、不可预测顺序的打分。 */
    fun stableScore(id: String, today: LocalDate): Long = ("%010d|%s|%s".format(today.toEpochDay(), today.year, id)).hashCode().toLong().let { if (it == Long.MIN_VALUE) 0 else it }
}

/** 轻量适配器：把划线/想法/手动记录装进统一的召回候选池。 */
data class RecallPoolEntry(override val recallId: String, override val recallKind: String, override val recallContent: String, override val recallAtSeconds: Long, override val recallBookId: String?, override val recallBookTitle: String) : DailyRecallPolicy.Candidate
