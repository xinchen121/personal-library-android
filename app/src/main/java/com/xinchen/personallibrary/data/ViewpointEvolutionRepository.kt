package com.xinchen.personallibrary.data

import com.xinchen.personallibrary.infrastructure.local.LibraryDao
import com.xinchen.personallibrary.infrastructure.local.TopicFindingRow
import com.xinchen.personallibrary.infrastructure.local.ViewpointChangeEntity
import kotlinx.coroutines.flow.Flow

/** 一个主题下的单期观点节点，带可点开的原 evidence 文本。 */
data class ViewpointNode(
    val findingId: String,
    val topic: String,
    val yearMonth: String,
    val content: String,
    val evidenceText: String,
)

/** 相邻两期表达差异超过阈值时产生的“可能变化”，等待用户确认。 */
data class ViewpointCandidate(
    val topic: String,
    val old: ViewpointNode,
    val new: ViewpointNode,
    val similarity: Float,
)

object ViewpointEvolutionPolicy {
    const val TYPE_DEEPENED = "DEEPENED"
    const val TYPE_SHAKEN = "SHAKEN"
    const val TYPE_REVISED = "REVISED"
    const val TYPE_OVERTURNED = "OVERTURNED"
    const val TYPE_DISMISSED = "DISMISSED"
    val CONFIRMABLE_TYPES = listOf(TYPE_DEEPENED, TYPE_SHAKEN, TYPE_REVISED, TYPE_OVERTURNED)

    /** 中文字符 bigram Dice 相似度：衡量两期表达是否“说的是同一件事的近似说法”。 */
    fun similarity(a: String, b: String): Float {
        val left = a.flatMap { if (it.isLetterOrDigit()) listOf(it) else emptyList() }.windowed(2) { it.joinToString("") }.toSet()
        val right = b.flatMap { if (it.isLetterOrDigit()) listOf(it) else emptyList() }.windowed(2) { it.joinToString("") }.toSet()
        if (left.isEmpty() || right.isEmpty()) return 1f
        val overlap = left.intersect(right).size.toFloat()
        return 2 * overlap / (left.size + right.size)
    }

    fun candidateId(topic: String, oldFindingId: String, newFindingId: String): String =
        "vp:${hash(topic)}:${hash(oldFindingId)}:${hash(newFindingId)}"

    /**
     * 从时间轴发现里推导“可能的观点变化”候选。只做确定性配对：同一主题下
     * 最早与最近的表达相似度低于阈值才成为候选；已由用户裁决过的组合不再出现。
     */
    fun candidates(rows: List<TopicFindingRow>, decided: List<ViewpointChangeEntity>, threshold: Float = 0.72f): List<ViewpointCandidate> {
        val decidedPairs = decided.map { Triple(it.topic, it.oldFindingId, it.newFindingId) }.toSet()
        return rows
            .filter { it.content.isNotBlank() }
            .groupBy { it.topic }
            .mapNotNull { (topic, items) ->
                val ordered = items.sortedWith(compareBy({ it.startAt }, { it.findingId }))
                val old = ordered.first()
                val new = ordered.last()
                if (old.findingId == new.findingId) return@mapNotNull null
                if (Triple(topic, old.findingId, new.findingId) in decidedPairs) return@mapNotNull null
                val score = similarity(old.content, new.content)
                if (score >= threshold) return@mapNotNull null
                ViewpointCandidate(topic, old.toNode(), new.toNode(), score)
            }
            .sortedByDescending { it.new.yearMonth }
    }

    fun changeId(candidate: ViewpointCandidate, type: String): String =
        "${candidateId(candidate.topic, candidate.old.findingId, candidate.new.findingId)}:$type"

    fun entity(candidate: ViewpointCandidate, type: String, reason: String): ViewpointChangeEntity = ViewpointChangeEntity(
        id = changeId(candidate, type),
        topic = candidate.topic,
        oldFindingId = candidate.old.findingId,
        newFindingId = candidate.new.findingId,
        oldYearMonth = candidate.old.yearMonth,
        newYearMonth = candidate.new.yearMonth,
        changeType = type,
        reason = reason.trim(),
    )

    private fun TopicFindingRow.toNode() = ViewpointNode(findingId, topic, yearMonth, content, evidenceText.orEmpty().ifBlank { content })

    private fun hash(value: String): String = Integer.toHexString(value.hashCode())
}

class ViewpointEvolutionRepository(private val dao: LibraryDao) {
    fun observeChanges(): Flow<List<ViewpointChangeEntity>> = dao.observeViewpointChanges()

    suspend fun snapshot(): Pair<List<ViewpointCandidate>, List<ViewpointChangeEntity>> {
        val rows = dao.getTopicFindings()
        val decided = dao.getViewpointChanges()
        return ViewpointEvolutionPolicy.candidates(rows, decided) to decided
    }

    suspend fun confirm(candidate: ViewpointCandidate, type: String, reason: String = "") {
        require(type in ViewpointEvolutionPolicy.CONFIRMABLE_TYPES) { "未知的变化类型" }
        dao.upsertViewpointChange(ViewpointEvolutionPolicy.entity(candidate, type, reason))
    }

    suspend fun dismiss(candidate: ViewpointCandidate, reason: String = "") {
        dao.upsertViewpointChange(ViewpointEvolutionPolicy.entity(candidate, ViewpointEvolutionPolicy.TYPE_DISMISSED, reason))
    }

    suspend fun remove(id: String) = dao.deleteViewpointChange(id)
}
