package com.xinchen.personallibrary.data

import com.xinchen.personallibrary.infrastructure.local.EvidenceChunkEntity
import com.xinchen.personallibrary.infrastructure.local.LibraryDao
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

data class CitationEvidence(
    val evidenceId: Long?, val sourceType: String, val sourceId: String, val bookId: String?,
    val source: String, val date: String, val content: String,
)

data class CitationDetail(
    val citationId: String, val kind: String, val title: String, val reason: String,
    val evidence: List<CitationEvidence>, val isSnapshotFallback: Boolean,
)

class CitationRepository(private val dao: LibraryDao) {
    suspend fun resolve(citationId: String): CitationDetail? {
        val saved = dao.getMessageCitation(citationId) ?: return null
        val ownerType = saved.ownerType
        val liveEvidence = when (ownerType) {
            "EVIDENCE" -> saved.ownerId.toLongOrNull()?.let { dao.getEvidenceChunk(it) }?.let(::listOf).orEmpty()
            "COGNITIVE" -> dao.getEvidenceForCognitive(saved.ownerId)
            "PROFILE" -> dao.getEvidenceForProfile(saved.ownerId)
            else -> emptyList()
        }
        val title = when (ownerType) {
            "COGNITIVE" -> dao.getCognitiveRecord(saved.ownerId)?.content
            "PROFILE" -> dao.getProfileClaim(saved.ownerId)?.statement
            else -> null
        }.orEmpty().ifBlank { saved.contentSnapshot }
        val evidence = liveEvidence.map(::evidence).ifEmpty {
            listOf(CitationEvidence(null, "snapshot", "", null, listOf(saved.bookTitle, saved.chapterTitle).filter(String::isNotBlank).joinToString(" · ").ifBlank { "历史引用快照" }, "", saved.contentSnapshot))
        }
        return CitationDetail(citationId, ownerType, title, saved.reason, evidence, liveEvidence.isEmpty())
    }

    private fun evidence(item: EvidenceChunkEntity) = CitationEvidence(
        item.id, item.sourceType, item.sourceId, item.bookId,
        listOf(item.bookTitle, item.chapterTitle).filter(String::isNotBlank).joinToString(" · ").ifBlank { sourceLabel(item.sourceType) },
        date(item.createdAt), item.content,
    )

    private fun sourceLabel(type: String) = when (type) {
        "highlight" -> "书中划线"
        "reflection" -> "微信读书想法"
        "thought" -> "你的个人想法"
        "conversation_message" -> "AI 对话"
        "assistant_message" -> "AI 回答"
        "conversation_summary" -> "会话摘要"
        else -> "本地证据"
    }

    private fun date(value: Long): String {
        if (value <= 0) return ""
        val seconds = if (value > 10_000_000_000L) value / 1000 else value
        return Instant.ofEpochSecond(seconds).atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("yyyy年M月d日"))
    }
}
