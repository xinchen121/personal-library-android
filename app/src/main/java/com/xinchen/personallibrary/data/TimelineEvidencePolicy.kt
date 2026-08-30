package com.xinchen.personallibrary.data

import com.xinchen.personallibrary.infrastructure.local.EvidenceChunkEntity
import java.time.Instant
import java.time.ZoneId
import java.time.YearMonth

internal data class TimelineEvidenceDescriptor(
    val evidenceId: String,
    val date: String,
    val yearMonth: String,
    val sourceType: String,
    val authorType: String,
    val semanticType: String,
    val sourceId: String,
    val bookId: String?,
    val bookTitle: String,
    val chapterTitle: String,
    val mood: String,
    val content: String,
)

internal object TimelineEvidencePolicy {
    private val allowedSources = setOf("highlight", "reflection", "thought", "conversation_message")
    private val sourcePriority = listOf("thought", "reflection", "highlight", "conversation_message")

    fun select(items: List<EvidenceChunkEntity>, limit: Int, zoneId: ZoneId): List<EvidenceChunkEntity> {
        require(limit > 0) { "limit must be positive" }
        val eligible = items
            .filter { it.createdAt > 0 && it.sourceType in allowedSources && it.content.isNotBlank() }
            .sortedBy { normalizedSeconds(it.createdAt) }
        if (eligible.size <= limit) return eligible

        val monthGroups = eligible.groupBy { month(it.createdAt, zoneId) }.toSortedMap()
        val selectedMonths = if (monthGroups.size <= limit) {
            monthGroups.entries.toList()
        } else {
            sampleEvenly(monthGroups.entries.toList(), limit)
        }
        val baseQuota = limit / selectedMonths.size
        val extraQuota = limit % selectedMonths.size
        val selected = selectedMonths.flatMapIndexed { index, entry ->
            val quota = baseQuota + if (index >= selectedMonths.size - extraQuota) 1 else 0
            selectWithinMonth(entry.value, quota)
        }.distinctBy(EvidenceChunkEntity::id).toMutableList()

        if (selected.size < limit) {
            val selectedIds = selected.mapTo(hashSetOf(), EvidenceChunkEntity::id)
            selected += sampleEvenly(eligible.filterNot { it.id in selectedIds }, limit - selected.size)
        }
        return selected.sortedBy { normalizedSeconds(it.createdAt) }.take(limit)
    }

    fun describe(item: EvidenceChunkEntity, zoneId: ZoneId): TimelineEvidenceDescriptor {
        val localDate = Instant.ofEpochSecond(normalizedSeconds(item.createdAt)).atZone(zoneId).toLocalDate()
        val isThought = item.sourceType == "thought"
        return TimelineEvidenceDescriptor(
            evidenceId = item.id.toString(),
            date = localDate.toString(),
            yearMonth = YearMonth.from(localDate).toString(),
            sourceType = item.sourceType,
            authorType = if (item.sourceType == "highlight") "IMPORTED" else "USER",
            semanticType = if (item.sourceType == "highlight") "READING_HIGHLIGHT" else "USER_EXPRESSION",
            sourceId = item.sourceId,
            bookId = item.bookId,
            bookTitle = if (isThought) "" else item.bookTitle,
            chapterTitle = if (isThought) "" else item.chapterTitle,
            mood = if (isThought) item.chapterTitle else "",
            content = item.content,
        )
    }

    private fun selectWithinMonth(items: List<EvidenceChunkEntity>, quota: Int): List<EvidenceChunkEntity> {
        if (items.size <= quota) return items
        val groups = items.groupBy(EvidenceChunkEntity::sourceType)
        val availableSources = sourcePriority.filter(groups::containsKey)
        if (availableSources.isEmpty()) return sampleEvenly(items, quota)

        val selected = mutableListOf<EvidenceChunkEntity>()
        val base = quota / availableSources.size
        val remainder = quota % availableSources.size
        availableSources.forEachIndexed { index, source ->
            val count = base + if (index < remainder) 1 else 0
            if (count > 0) selected += sampleEvenly(groups.getValue(source).sortedBy { normalizedSeconds(it.createdAt) }, count)
        }
        if (selected.size < quota) {
            val selectedIds = selected.mapTo(hashSetOf(), EvidenceChunkEntity::id)
            selected += sampleEvenly(items.filterNot { it.id in selectedIds }, quota - selected.size)
        }
        return selected.distinctBy(EvidenceChunkEntity::id).take(quota)
    }

    private fun month(createdAt: Long, zoneId: ZoneId): YearMonth = YearMonth.from(
        Instant.ofEpochSecond(normalizedSeconds(createdAt)).atZone(zoneId),
    )

    private fun <T> sampleEvenly(items: List<T>, limit: Int): List<T> {
        if (limit <= 0 || items.isEmpty()) return emptyList()
        if (items.size <= limit) return items
        if (limit == 1) return listOf(items[items.lastIndex / 2])
        return (0 until limit).map { index ->
            items[(index.toLong() * (items.size - 1) / (limit - 1)).toInt()]
        }.distinct()
    }

    private fun normalizedSeconds(value: Long): Long = if (value > 10_000_000_000L) value / 1000 else value
}
